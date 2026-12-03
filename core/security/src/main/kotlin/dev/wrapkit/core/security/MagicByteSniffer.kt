package dev.wrapkit.core.security

import dev.wrapkit.core.model.WrapKitFileType
import java.io.InputStream

/**
 * Inspects file magic bytes and structural headers independently of user-supplied filenames.
 */
object MagicByteSniffer {

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun detect(headerBytes: ByteArray, declaredMimeType: String? = null, fileName: String? = null): WrapKitFileType {
        if (headerBytes.isEmpty()) return WrapKitFileType.TEXT

        if (startsWith(headerBytes, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))) {
            return WrapKitFileType.IMAGE
        }
        if (startsWith(headerBytes, byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))) {
            return WrapKitFileType.IMAGE
        }
        if (startsWith(headerBytes, "GIF87a".encodeToByteArray()) ||
            startsWith(headerBytes, "GIF89a".encodeToByteArray())
        ) {
            return WrapKitFileType.IMAGE
        }
        if (headerBytes.size >= 12 &&
            startsWith(headerBytes, "RIFF".encodeToByteArray()) &&
            sliceEquals(headerBytes, 8, "WEBP".encodeToByteArray())
        ) {
            return WrapKitFileType.IMAGE
        }
        if (headerBytes.size >= 12 &&
            startsWith(headerBytes, "RIFF".encodeToByteArray()) &&
            sliceEquals(headerBytes, 8, "WAVE".encodeToByteArray())
        ) {
            return WrapKitFileType.AUDIO
        }
        if (startsWith(headerBytes, "%PDF-".encodeToByteArray())) {
            return WrapKitFileType.PDF
        }
        if (startsWith(headerBytes, byteArrayOf(0x50, 0x4B, 0x03, 0x04)) ||
            startsWith(headerBytes, byteArrayOf(0x50, 0x4B, 0x05, 0x06))
        ) {
            return WrapKitFileType.ZIP
        }
        if (startsWith(headerBytes, "ID3".encodeToByteArray()) ||
            startsWith(headerBytes, "fLaC".encodeToByteArray()) ||
            startsWith(headerBytes, "OggS".encodeToByteArray())
        ) {
            return WrapKitFileType.AUDIO
        }
        if (headerBytes.size >= 12 && sliceEquals(headerBytes, 4, "ftyp".encodeToByteArray())) {
            val brand = headerBytes.copyOfRange(8, 12).decodeToString()
            return when {
                brand.startsWith("avif") || brand.startsWith("heic") || brand.startsWith("mif1") -> WrapKitFileType.IMAGE
                brand.startsWith("M4A") || brand.startsWith("M4B") || declaredMimeType?.startsWith("audio/") == true -> WrapKitFileType.AUDIO
                else -> WrapKitFileType.VIDEO
            }
        }
        if (startsWith(headerBytes, "wOFF".encodeToByteArray()) ||
            startsWith(headerBytes, "wOF2".encodeToByteArray()) ||
            startsWith(headerBytes, byteArrayOf(0x00, 0x01, 0x00, 0x00)) ||
            startsWith(headerBytes, "OTTO".encodeToByteArray())
        ) {
            return WrapKitFileType.FONT
        }

        if (isMostlyText(headerBytes)) {
            val preview = headerBytes.decodeToString().trimStart()
            if (preview.startsWith("<svg", ignoreCase = true) ||
                (preview.startsWith("<?xml", ignoreCase = true) && preview.contains("<svg", ignoreCase = true))
            ) {
                return WrapKitFileType.SVG
            }
            if (preview.startsWith("<")) return WrapKitFileType.XML
            if (preview.startsWith("{") || preview.startsWith("[")) return WrapKitFileType.JSON
            if (declaredMimeType?.contains("csv", ignoreCase = true) == true ||
                fileName?.endsWith(".csv", ignoreCase = true) == true ||
                fileName?.endsWith(".tsv", ignoreCase = true) == true
            ) {
                return WrapKitFileType.CSV
            }
            if (fileName?.endsWith(".md", ignoreCase = true) == true ||
                fileName?.endsWith(".markdown", ignoreCase = true) == true
            ) {
                return WrapKitFileType.MARKDOWN
            }
            if (fileName?.endsWith(".yaml", ignoreCase = true) == true ||
                fileName?.endsWith(".yml", ignoreCase = true) == true
            ) {
                return WrapKitFileType.YAML
            }
            if (looksLikeCsv(preview)) return WrapKitFileType.CSV
            return WrapKitFileType.TEXT
        }

        return WrapKitFileType.BINARY
    }

    fun readHeader(stream: InputStream, maxBytes: Int = 2048): ByteArray {
        val buf = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total == maxBytes) buf else buf.copyOf(total)
    }

    private fun startsWith(data: ByteArray, prefix: ByteArray): Boolean =
        data.size >= prefix.size && sliceEquals(data, 0, prefix)

    private fun sliceEquals(data: ByteArray, offset: Int, target: ByteArray): Boolean {
        if (offset + target.size > data.size) return false
        for (i in target.indices) {
            if (data[offset + i] != target[i]) return false
        }
        return true
    }

    private fun isMostlyText(bytes: ByteArray): Boolean {
        var controlCount = 0
        for (b in bytes) {
            val unsigned = b.toInt() and 0xFF
            if (unsigned == 0) return false
            if (unsigned < 0x20 && unsigned != 0x09 && unsigned != 0x0A && unsigned != 0x0D) {
                controlCount++
            }
        }
        return controlCount <= (bytes.size / 20)
    }

    private fun looksLikeCsv(preview: String): Boolean {
        val lines = preview.lines().filter { it.isNotBlank() }.take(4)
        if (lines.size < 2) return false
        val firstCommas = lines.first().count { it == ',' }
        if (firstCommas < 1) return false
        return lines.all { it.count { ch -> ch == ',' } == firstCommas }
    }
}
