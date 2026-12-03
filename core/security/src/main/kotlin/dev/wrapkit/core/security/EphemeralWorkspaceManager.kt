package dev.wrapkit.core.security

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.wrapkit.core.model.EphemeralJobWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import java.util.Arrays
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages app-private ephemeral job directories and per-session cryptographic erase.
 *
 * Sensitive temporary artifacts are encrypted with an ephemeral AES-256-GCM key held only for the
 * lifetime of the active job. Deleting files and discarding the key avoids unreliable NAND physical
 * overwrite claims on flash storage (aligned with NIST SP 800-88 cryptographic erase guidance).
 */
class EphemeralWorkspaceManager(context: Context) {

    private val workRoot: File = File(context.cacheDir, "ephemeral_work").apply { mkdirs() }
    private val secureRandom = SecureRandom()

    fun registerLifecycleSweep() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) {
                    sweepStaleTempFiles()
                }
            },
        )
    }

    suspend fun <T> withJobWorkspace(
        encryptTempArtifacts: Boolean = false,
        block: suspend (workspace: EphemeralSessionWorkspace) -> T,
    ): T {
        val jobDir = File(workRoot, "job_${UUID.randomUUID()}").apply { mkdirs() }
        val keyMaterial = if (encryptTempArtifacts) generateEphemeralAesKey() else null
        val session = EphemeralSessionWorkspace(jobDir, keyMaterial, secureRandom)
        return try {
            block(session)
        } finally {
            session.destroy()
            withContext(Dispatchers.IO) {
                jobDir.deleteRecursively()
            }
        }
    }

    fun sweepStaleTempFiles(maxAgeMillis: Long = 0L): Int {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        var removedCount = 0
        workRoot.listFiles()?.forEach { entry ->
            if (maxAgeMillis == 0L || entry.lastModified() <= cutoff) {
                if (entry.deleteRecursively()) {
                    removedCount++
                }
            }
        }
        return removedCount
    }

    fun totalTempBytes(): Long = computeDirectorySize(workRoot)

    private fun generateEphemeralAesKey(): EphemeralKeyHandle {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256, secureRandom)
        val key = generator.generateKey()
        return EphemeralKeyHandle(key)
    }

    private fun computeDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) sum += file.length()
        }
        return sum
    }
}

class EphemeralKeyHandle(private var key: SecretKey?) {
    fun requireKey(): SecretKey =
        key ?: throw IllegalStateException("Ephemeral session key has been destroyed")

    fun destroy() {
        runCatching { key?.destroy() }
        key = null
    }
}

class EphemeralSessionWorkspace(
    override val rootDir: File,
    private val keyHandle: EphemeralKeyHandle?,
    private val secureRandom: SecureRandom,
) : EphemeralJobWorkspace {

    override fun allocateTempFile(prefix: String, suffix: String): File {
        val safePrefix = prefix.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "tmp" }
        val safeSuffix = if (suffix.startsWith(".")) suffix else ".$suffix"
        return File.createTempFile(safePrefix, safeSuffix, rootDir)
    }

    fun writeSensitiveBytes(target: File, plaintext: ByteArray) {
        val handle = keyHandle
        if (handle == null) {
            target.writeBytes(plaintext)
            return
        }
        val iv = ByteArray(12).also(secureRandom::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, handle.requireKey(), GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext)
        target.outputStream().use { out ->
            out.write(iv)
            out.write(ciphertext)
        }
    }

    fun readSensitiveBytes(source: File): ByteArray {
        val handle = keyHandle ?: return source.readBytes()
        val all = source.readBytes()
        require(all.size >= 13) { "Corrupt ephemeral encrypted artifact" }
        val iv = all.copyOfRange(0, 12)
        val ciphertext = all.copyOfRange(12, all.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, handle.requireKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    internal fun destroy() {
        keyHandle?.destroy()
        rootDir.deleteRecursively()
    }
}

/**
 * Best-effort clearing of mutable secret buffers as risk reduction (does not guarantee erasure
 * of immutable JVM Strings or prior GC heap copies).
 */
object BestEffortSecretBuffer {
    fun clear(buffer: CharArray?) {
        if (buffer != null) Arrays.fill(buffer, '\u0000')
    }

    fun clear(buffer: ByteArray?) {
        if (buffer != null) Arrays.fill(buffer, 0.toByte())
    }
}
