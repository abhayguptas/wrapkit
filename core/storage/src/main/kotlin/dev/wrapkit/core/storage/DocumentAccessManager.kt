package dev.wrapkit.core.storage

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.core.security.MagicByteSniffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single centralized abstraction over Android ContentResolver, Photo Picker, SAF,
 * Share Sheet intents, and explicit user-triggered clipboard paste.
 */
@Singleton
class DocumentAccessManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val resolver: ContentResolver = context.contentResolver

    suspend fun inspectUri(
        uri: Uri,
        policy: ResourcePolicy = ResourcePolicy(),
    ): Result<InputStreamSource> = withContext(Dispatchers.IO) {
        runCatching {
            validateUriSafety(uri)
            val (name, declaredSize) = queryDisplayNameAndSize(uri)
            val mime = resolver.getType(uri)
            val header = resolver.openInputStream(uri)?.use { stream ->
                MagicByteSniffer.readHeader(stream, maxBytes = 4096)
            } ?: throw IllegalStateException("Unable to open stream for selected document")

            val actualSize = if (declaredSize >= 0L) declaredSize else measureStreamSizeBounded(uri, policy.maxInputBytes)
            if (actualSize > policy.maxInputBytes) {
                throw IllegalArgumentException(
                    "File '$name' (${actualSize / (1024 * 1024)} MB) exceeds safety limit of " +
                        "${policy.maxInputBytes / (1024 * 1024)} MB for this tool.",
                )
            }

            val detected = MagicByteSniffer.detect(header, mime, name)
            InputStreamSource(
                id = UUID.randomUUID().toString(),
                displayName = name,
                declaredMimeType = mime,
                detectedType = detected,
                byteSize = actualSize,
                openBytes = {
                    withContext(Dispatchers.IO) {
                        readBoundedBytes(uri, policy.maxInputBytes)
                    }
                },
                copyToFile = { target ->
                    withContext(Dispatchers.IO) {
                        copyBoundedToFile(uri, target, policy.maxInputBytes)
                    }
                },
                sourceUriString = uri.toString(),
            )
        }
    }

    suspend fun extractIncomingShareUris(intent: Intent?): IncomingDropPayload =
        withContext(Dispatchers.IO) {
            if (intent == null) return@withContext IncomingDropPayload.Empty
            when (intent.action) {
                Intent.ACTION_SEND -> {
                    @Suppress("DEPRECATION")
                    val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    when {
                        uri != null -> {
                            val inspected = inspectUri(uri).getOrNull()
                            if (inspected != null) {
                                IncomingDropPayload.Files(listOf(uri), listOf(inspected))
                            } else {
                                IncomingDropPayload.Empty
                            }
                        }
                        !sharedText.isNullOrBlank() -> IncomingDropPayload.SharedText(sharedText)
                        else -> IncomingDropPayload.Empty
                    }
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    @Suppress("DEPRECATION")
                    val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                    val sources = uris.mapNotNull { inspectUri(it).getOrNull() }
                    if (sources.isNotEmpty()) {
                        IncomingDropPayload.Files(uris, sources)
                    } else {
                        IncomingDropPayload.Empty
                    }
                }
                Intent.ACTION_VIEW -> {
                    val uri = intent.data ?: return@withContext IncomingDropPayload.Empty
                    val inspected = inspectUri(uri).getOrNull() ?: return@withContext IncomingDropPayload.Empty
                    IncomingDropPayload.Files(listOf(uri), listOf(inspected))
                }
                else -> IncomingDropPayload.Empty
            }
        }

    fun takePersistableReadPermissionIfOptedIn(uri: Uri, userOptedInRetainedFiles: Boolean) {
        if (!userOptedInRetainedFiles) return
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    /**
     * Explicit user-initiated Paste only — never called automatically on foreground resume.
     */
    fun readClipboardOnUserAction(): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        if (!clipboard.hasPrimaryClip()) return null
        val desc = clipboard.primaryClipDescription ?: return null
        if (!desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) &&
            !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
        ) {
            return null
        }
        val item = clipboard.primaryClip?.getItemAt(0) ?: return null
        return item.coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() }
    }

    suspend fun writeToSafDestination(sourceFile: File, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                validateUriSafety(destinationUri)
                SafWriteCleaner.writeWithRollback(
                    sourceFile = sourceFile,
                    openOutput = { resolver.openOutputStream(destinationUri, "w") },
                    deletePartial = { deleteSafUriBestEffort(destinationUri) },
                )
                Result.success(Unit)
            } catch (c: CancellationException) {
                throw c
            } catch (
                @Suppress("TooGenericExceptionCaught")
                t: Throwable,
            ) {
                val mapped = if (SafWriteCleaner.isOutOfSpaceError(t)) {
                    IOException(SafWriteCleaner.userMessageForFailure("Save failed", t), t)
                } else {
                    t
                }
                Result.failure(mapped)
            }
        }

    /**
     * Removes a pre-created or partially written SAF destination document so aborted exports never
     * leave corrupt 0-byte or truncated files visible to the user or indexed by media galleries.
     */
    suspend fun deleteSafDestination(uri: Uri): Boolean = withContext(NonCancellable + Dispatchers.IO) {
        deleteSafUriBestEffort(uri)
    }

    private fun deleteSafUriBestEffort(uri: Uri): Boolean = runCatching {
        validateUriSafety(uri)
        when {
            uri.scheme == ContentResolver.SCHEME_FILE -> uri.path?.let { File(it).delete() } ?: false
            DocumentsContract.isDocumentUri(context, uri) -> {
                runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                    .getOrElse { resolver.delete(uri, null, null) > 0 }
            }
            else -> resolver.delete(uri, null, null) > 0
        }
    }.getOrDefault(false)

    private fun validateUriSafety(uri: Uri) {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val path = uri.path.orEmpty()
            val appDataDir = context.dataDir.canonicalPath
            val canonical = File(path).canonicalPath
            if (canonical.startsWith(appDataDir)) {
                throw SecurityException("Rejected internal app-private file URI")
            }
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = "document"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        return name to size
    }

    private fun measureStreamSizeBounded(uri: Uri, maxBytes: Long): Long {
        resolver.openInputStream(uri)?.use { stream ->
            return countBounded(stream, maxBytes)
        } ?: throw IllegalStateException("Unable to inspect input size")
    }

    private fun countBounded(stream: InputStream, maxBytes: Long): Long {
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Input exceeds maximum allowed size of ${maxBytes / (1024 * 1024)} MB")
            }
        }
        return total
    }

    private fun readBoundedBytes(uri: Uri, maxBytes: Long): ByteArray {
        val stream = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open input document")
        return stream.use { input ->
            val buf = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("Document exceeds maximum memory buffer limit")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun copyBoundedToFile(uri: Uri, target: File, maxBytes: Long) {
        val stream = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open input document")
        try {
            stream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(16384)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) {
                            throw IllegalArgumentException("Document exceeds tool size policy")
                        }
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            }
        } catch (
            @Suppress("TooGenericExceptionCaught")
            t: Throwable,
        ) {
            runCatching { target.delete() }
            throw t
        }
    }
}

/**
 * Shared atomic-intent SAF transfer helper and out-of-space classifier used across export workers,
 * foreground staging, and Media3 pipelines so failed exports never leave partial artifacts behind.
 */
object SafWriteCleaner {
    fun writeWithRollback(
        sourceFile: File,
        openOutput: () -> OutputStream?,
        deletePartial: () -> Unit,
    ) {
        try {
            val stream = openOutput()
                ?: throw IOException("Could not open destination output stream")
            stream.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output)
                }
                output.flush()
            }
        } catch (
            @Suppress("TooGenericExceptionCaught")
            t: Throwable,
        ) {
            runCatching { deletePartial() }
            throw t
        }
    }

    fun isOutOfSpaceError(throwable: Throwable?): Boolean {
        var cur = throwable
        var depth = 0
        while (cur != null && depth < 12) {
            if (cur is ErrnoException && cur.errno == OsConstants.ENOSPC) return true
            val msg = cur.message?.lowercase().orEmpty()
            if (msg.contains("enospc") || msg.contains("no space left") || msg.contains("disk full")) {
                return true
            }
            cur = cur.cause
            depth++
        }
        return false
    }

    fun userMessageForFailure(action: String, throwable: Throwable?): String =
        if (isOutOfSpaceError(throwable)) {
            "Not enough storage space to complete export. Your original file was not modified."
        } else {
            "$action: ${throwable?.message ?: "Unexpected I/O error"}"
        }
}

sealed interface IncomingDropPayload {
    data object Empty : IncomingDropPayload
    data class SharedText(val text: String) : IncomingDropPayload
    data class Files(val uris: List<Uri>, val sources: List<InputStreamSource>) : IncomingDropPayload
}
