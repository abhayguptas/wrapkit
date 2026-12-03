package dev.wrapkit.core.security

import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Enforces Zip-Slip path containment and Zip-Bomb decompression limits via actual stream counting.
 */
object ZipSecurityGuard {

    data class Policy(
        val maxEntries: Int = 5_000,
        val maxUncompressedBytes: Long = 256L * 1024L * 1024L,
        val maxCompressionRatio: Double = 100.0,
    )

    data class ExtractionSummary(
        val extractedFiles: List<File>,
        val totalBytes: Long,
        val entryCount: Int,
    )

    class ZipSecurityException(message: String) : SecurityException(message)

    fun safeExtract(
        zipStream: InputStream,
        destinationDir: File,
        compressedSizeHint: Long? = null,
        policy: Policy = Policy(),
    ): ExtractionSummary {
        destinationDir.mkdirs()
        val canonicalDest = destinationDir.canonicalPath + File.separator
        val extracted = mutableListOf<File>()
        var totalBytes = 0L
        var entries = 0

        ZipInputStream(zipStream).use { zis ->
            val buffer = ByteArray(8192)
            while (true) {
                val entry = zis.nextEntry ?: break
                entries++
                if (entries > policy.maxEntries) {
                    throw ZipSecurityException("Archive exceeds max entry limit (${policy.maxEntries})")
                }

                val targetFile = File(destinationDir, entry.name)
                val canonicalTarget = targetFile.canonicalPath
                if (canonicalTarget != destinationDir.canonicalPath &&
                    !canonicalTarget.startsWith(canonicalDest)
                ) {
                    throw ZipSecurityException("Blocked Zip-Slip path traversal: ${entry.name}")
                }

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    targetFile.outputStream().use { out ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > policy.maxUncompressedBytes) {
                                throw ZipSecurityException(
                                    "Archive exceeds max uncompressed size (${policy.maxUncompressedBytes} bytes)",
                                )
                            }
                            if (compressedSizeHint != null && compressedSizeHint > 1024L) {
                                val ratio = totalBytes.toDouble() / compressedSizeHint.toDouble()
                                if (ratio > policy.maxCompressionRatio) {
                                    throw ZipSecurityException(
                                        "Suspected Zip-Bomb compression ratio (${String.format("%.1f", ratio)}x)",
                                    )
                                }
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                    extracted += targetFile
                }
                zis.closeEntry()
            }
        }
        return ExtractionSummary(extracted, totalBytes, entries)
    }
}
