package dev.wrapkit.engines.platform

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class Wave1PlatformEnginesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testContext(): ToolExecutionContext {
        val dir = tempFolder.newFolder()
        return object : ToolExecutionContext {
            override val coroutineContext: CoroutineContext = EmptyCoroutineContext
            override val workspace = object : EphemeralJobWorkspace {
                override val rootDir: File = dir
                override fun allocateTempFile(prefix: String, suffix: String): File =
                    File.createTempFile(prefix, suffix, dir)
            }
            override val progress = ProgressReporter { _, _ -> }
            override val policy = ResourcePolicy()
            override fun checkCancelled() = Unit
        }
    }

    private fun memSource(
        id: String,
        name: String,
        bytes: ByteArray,
        type: WrapKitFileType = WrapKitFileType.BINARY,
    ) = InputStreamSource(
        id = id,
        displayName = name,
        declaredMimeType = null,
        detectedType = type,
        byteSize = bytes.size.toLong(),
        openBytes = { bytes },
        copyToFile = { it.writeBytes(bytes) },
    )

    @Test
    fun `checksum verifier, duplicate finder, zip tree, line ending fixer, and batch renamer work`() = runTest {
        val ctx = testContext()
        val sample = "hello\r\nworld  \r\n".encodeToByteArray()
        val sha256 = MessageDigest.getInstance("SHA-256").digest(sample)
            .joinToString("") { String.format(Locale.US, "%02x", it) }

        val matchRes = FileChecksumVerifyEngine().execute(
            ToolInput.SingleFile(memSource("1", "a.txt", sample, WrapKitFileType.TEXT), mapOf("expected" to sha256)),
            ctx,
        ) as ToolResult.Success
        assertThat(matchRes.output.rawSummaryText).contains("MATCH (SHA-256 verified)")

        val mismatchRes = FileChecksumVerifyEngine().execute(
            ToolInput.SingleFile(memSource("2", "a.txt", sample, WrapKitFileType.TEXT), mapOf("expected" to "deadbeef")),
            ctx,
        ) as ToolResult.Success
        assertThat(mismatchRes.output.rawSummaryText).contains("MISMATCH")

        val dupRes = DuplicateFileFinderEngine().execute(
            ToolInput.MultiFile(
                listOf(
                    memSource("d1", "copy1.bin", sample),
                    memSource("d2", "copy2.bin", sample),
                    memSource("d3", "other.bin", "different".encodeToByteArray()),
                ),
            ),
            ctx,
        ) as ToolResult.Success
        assertThat(dupRes.output.rawSummaryText).contains("Duplicate Groups: 1")

        val zipBytes = ByteArrayOutputStream().also { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("docs/readme.txt"))
                zos.write("hi".encodeToByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        val tree = ZipTreeViewerEngine().execute(
            ToolInput.SingleFile(memSource("z1", "bundle.zip", zipBytes, WrapKitFileType.ZIP)),
            ctx,
        ) as ToolResult.Success
        assertThat(tree.output.primaryText).contains("├─ readme.txt")

        val eolRes = LineEndingBomFixerEngine().execute(
            ToolInput.SingleFile(memSource("e1", "crlf.txt", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + sample, WrapKitFileType.TEXT)),
            ctx,
        ) as ToolResult.Success
        assertThat(eolRes.output.artifacts.first().file.readText()).isEqualTo("hello\nworld\n")

        val renameRes = BatchRenamePreviewEngine().execute(
            ToolInput.MultiFile(
                listOf(memSource("r1", "file one.txt", "1".encodeToByteArray())),
                mapOf("prefix" to "pre_", "find_regex" to "\\s+", "replace_with" to "_", "add_index" to "true"),
            ),
            ctx,
        ) as ToolResult.Success
        assertThat(renameRes.output.artifacts.first().file.exists()).isTrue()
    }

    @Test
    fun `file aes256 gcm round trip and wav header writer work cleanly`() = runTest {
        val ctx = testContext()
        val secretPayload = "Sensitive payroll CSV row\nAlice,9000".encodeToByteArray()

        val encRes = FileAesEncryptorEngine().execute(
            ToolInput.SingleFile(
                memSource("f1", "payroll.csv", secretPayload, WrapKitFileType.CSV),
                mapOf("passphrase" to "correct-horse-battery"),
            ),
            ctx,
        ) as ToolResult.Success
        val encFile = encRes.output.artifacts.first().file
        assertThat(encFile.readBytes().copyOfRange(0, 8).decodeToString()).isEqualTo("WKITENC1")

        val wrongDecrypt = FileAesEncryptorEngine().execute(
            ToolInput.SingleFile(
                memSource("f2", "payroll.csv.wkitenc", encFile.readBytes()),
                mapOf("passphrase" to "wrong-pass"),
            ),
            ctx,
        )
        assertThat(wrongDecrypt).isInstanceOf(ToolResult.Failure::class.java)

        val rightDecrypt = FileAesEncryptorEngine().execute(
            ToolInput.SingleFile(
                memSource("f3", "payroll.csv.wkitenc", encFile.readBytes()),
                mapOf("passphrase" to "correct-horse-battery"),
            ),
            ctx,
        ) as ToolResult.Success
        assertThat(rightDecrypt.output.artifacts.first().file.readBytes()).isEqualTo(secretPayload)

        val wavFile = ctx.workspace.allocateTempFile("test", ".wav")
        PcmAudioHelper.writeWav(wavFile, 44_100, 1, shortArrayOf(0, 1000, -1000))
        val wavBytes = wavFile.readBytes()
        assertThat(wavBytes.copyOfRange(0, 4).decodeToString()).isEqualTo("RIFF")
        assertThat(wavBytes.copyOfRange(8, 12).decodeToString()).isEqualTo("WAVE")

        val gifOut = ByteArrayOutputStream()
        PureKotlinGif89Encoder(gifOut, 2, 2, 10).apply {
            writeHeader()
            finish()
        }
        val gifBytes = gifOut.toByteArray()
        assertThat(gifBytes.copyOfRange(0, 6).decodeToString()).isEqualTo("GIF89a")
        assertThat(gifBytes.last()).isEqualTo(0x3B.toByte())
    }
}
