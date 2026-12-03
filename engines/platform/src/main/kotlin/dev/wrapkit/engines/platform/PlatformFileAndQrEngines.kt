package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import dev.wrapkit.core.model.InspectorSection
import dev.wrapkit.core.model.MetricItem
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.ln

class FileInspectorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "file-inspector",
        title = "File Inspector & Hex",
        subtitle = "Magic-byte signature, MIME check, Shannon entropy, SHA-256, and hex header",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY,
            WrapKitFileType.IMAGE,
            WrapKitFileType.PDF,
            WrapKitFileType.ZIP,
            WrapKitFileType.TEXT,
            WrapKitFileType.CSV,
            WrapKitFileType.JSON,
        ),
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("hash-generator", "exif-privacy"),
        keywords = persistentListOf("file", "magic bytes", "hex", "sha256", "entropy", "signature"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select any file to inspect.")
        if (file.byteSize > policy.maxInputBytes) {
            return ValidationResult.Invalid("File exceeds ${policy.maxInputBytes / (1024 * 1024)} MB inspection cap.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select a file to inspect.", "MISSING_FILE")

        val tempFile = context.workspace.allocateTempFile("inspect", ".bin")
        single.file.copyToFile(tempFile)
        context.checkCancelled()

        val sha256 = MessageDigest.getInstance("SHA-256")
        val md5 = MessageDigest.getInstance("MD5")
        val counts = LongArray(256)
        var total = 0L
        val headBytes = ByteArray(256)
        var headRead = 0

        RandomAccessFile(tempFile, "r").use { raf ->
            val buf = ByteArray(16384)
            while (true) {
                context.checkCancelled()
                val n = raf.read(buf)
                if (n <= 0) break
                sha256.update(buf, 0, n)
                md5.update(buf, 0, n)
                if (headRead < headBytes.size) {
                    val toCopy = minOf(n, headBytes.size - headRead)
                    System.arraycopy(buf, 0, headBytes, headRead, toCopy)
                    headRead += toCopy
                }
                for (i in 0 until n) {
                    counts[buf[i].toInt() and 0xFF]++
                }
                total += n
            }
        }

        val entropy = computeShannonEntropy(counts, total)
        val hexDump = formatHexPreview(headBytes, headRead)
        val shaHex = sha256.digest().joinToString("") { "%02x".format(it) }
        val md5Hex = md5.digest().joinToString("") { "%02x".format(it) }

        val sections = listOf(
            InspectorSection(
                title = "IDENTITY & TYPE",
                entries = listOf(
                    "Display Name" to single.file.displayName,
                    "Size" to "${formatBytes(total)} ($total bytes)",
                    "Detected Type" to single.file.detectedType.name,
                    "Declared MIME" to (single.file.declaredMimeType ?: "Unknown"),
                    "Shannon Entropy" to "${"%.3f".format(entropy)} / 8.000 bits/byte",
                ),
            ),
            InspectorSection(
                title = "CRYPTOGRAPHIC CHECKSUMS",
                entries = listOf(
                    "SHA-256" to shaHex,
                    "MD5 (legacy)" to md5Hex,
                ),
            ),
            InspectorSection(
                title = "HEADER HEX (FIRST $headRead BYTES)",
                entries = listOf("Dump" to hexDump),
            ),
        )

        val summaryText = sections.joinToString("\n\n") { sec ->
            "[${sec.title}]\n" + sec.entries.joinToString("\n") { "${it.first}: ${it.second}" }
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = single.file.displayName,
                sections = sections,
                rawSummaryText = summaryText,
            ),
        )
    }

    private fun computeShannonEntropy(counts: LongArray, total: Long): Double {
        if (total == 0L) return 0.0
        var h = 0.0
        for (c in counts) {
            if (c > 0) {
                val p = c.toDouble() / total.toDouble()
                h -= p * (ln(p) / ln(2.0))
            }
        }
        return h
    }

    private fun formatHexPreview(bytes: ByteArray, length: Int): String {
        val sb = StringBuilder()
        var offset = 0
        while (offset < length) {
            val end = minOf(offset + 16, length)
            sb.append("%04X: ".format(offset))
            for (i in offset until end) {
                sb.append("%02X ".format(bytes[i]))
            }
            for (i in end until offset + 16) sb.append("   ")
            sb.append(" ")
            for (i in offset until end) {
                val c = bytes[i].toInt() and 0xFF
                sb.append(if (c in 32..126) c.toChar() else '.')
            }
            sb.appendLine()
            offset += 16
        }
        return sb.toString().trimEnd()
    }
}

class QrScannerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "qr-scanner",
        title = "Offline QR & Barcode Scanner",
        subtitle = "Scan live with camera or decode QR codes from local images",
        primaryCategory = ToolCategory.UTILITIES,
        categories = persistentSetOf(ToolCategory.UTILITIES, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        archetype = WorkspaceArchetype.CUSTOM_QR_SCANNER,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("qr-generator", "url-codec"),
        keywords = persistentListOf("qr", "scan", "camera", "barcode", "decode"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        when (input) {
            is ToolInput.SingleFile -> ValidationResult.Valid
            is ToolInput.Text -> if (input.text.isNotBlank()) ValidationResult.Valid else ValidationResult.Invalid("Scan a QR code or pick an image.")
            else -> ValidationResult.Invalid("Scan a QR code or select an image.")
        }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        if (input is ToolInput.Text) {
            return ToolResult.Success(
                ToolOutput.TextResult(
                    primaryText = input.text,
                    formatLabel = "QR DECODED",
                    metrics = listOf(MetricItem("Length", "${input.text.length} chars")),
                ),
            )
        }
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select an image containing a QR code.", "MISSING_IMAGE")
        val tempImg = context.workspace.allocateTempFile("qr_img", ".bin")
        single.file.copyToFile(tempImg)
        context.checkCancelled()

        val (bitmap, _) = SafeBitmapDecoder.decodeBounded(tempImg, 4_000_000L)
        val decoded = decodeBitmapQr(bitmap)
        bitmap.recycle()

        return if (decoded != null) {
            ToolResult.Success(
                ToolOutput.TextResult(
                    primaryText = decoded.first,
                    formatLabel = decoded.second,
                    metrics = listOf(MetricItem("Format", decoded.second)),
                ),
            )
        } else {
            ToolResult.Failure("No QR code or barcode detected in that image.", "QR_NOT_FOUND")
        }
    }

    companion object {
        fun decodeBitmapQr(bitmap: Bitmap): Pair<String, String>? {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            return runCatching {
                val res = MultiFormatReader().decode(binaryBitmap)
                res.text to res.barcodeFormat.name
            }.getOrNull()
        }
    }
}

object PlatformEngines {
    fun all(context: Context): List<ToolEngine<out ToolInput, out ToolOutput>> = listOf(
        // Images (7)
        ImageCompressorEngine(),
        ImageResizerEngine(),
        ImageConverterEngine(),
        ExifPrivacyEngine(),
        ImageTransformAndFilterEngine(),
        ImageBlurPixelateEngine(),
        BatchImageOptimizeEngine(),
        // PDF (9)
        MergePdfEngine(context),
        SplitPdfEngine(context),
        ImagesToPdfEngine(context),
        PdfTextAndMetadataEngine(context),
        PdfPageOrganizerEngine(context),
        PdfWatermarkEngine(context),
        PdfCompressorEngine(context),
        PdfProtectEngine(context),
        PdfMetadataStripEngine(context),
        PdfRedactorEngine(context),
        // Files (5)
        FileInspectorEngine(),
        ZipCreatorEngine(),
        ZipBrowserEngine(),
        ZipSafeExtractorEngine(),
        FileCompareEngine(),
        // Business (1)
        PdfInvoiceGeneratorEngine(),
        // Design & Social (2)
        ImagePaletteExtractorEngine(),
        SocialImageFramingEngine(),
        // Media (5 + 5 = 10 platform, +1 pure SRT = 11 total)
        MediaMetadataInspectorEngine(),
        VideoTrimAndCompressEngine(context),
        AudioExtractAndTrimEngine(context),
        VideoFrameExtractEngine(),
        MediaMetadataStripRemuxEngine(),
        VideoCropAspectEngine(context),
        VideoSpeedEngine(context),
        VideoToGifEngine(),
        AudioGainFadeEngine(),
        AudioWaveformVisualizerEngine(),
        // Utilities (1)
        QrScannerEngine(),
        // Wave 1 Images, Design & Social (7)
        SocialGridSplitterEngine(),
        SocialSafeZoneEngine(),
        SvgToPngEngine(),
        AppIconFaviconPackEngine(),
        ImageCollageStitchEngine(),
        ColorblindImageSimEngine(),
        ImageAsciiArtEngine(),
        // Wave 1 Files (5)
        FileChecksumVerifyEngine(),
        DuplicateFileFinderEngine(),
        ZipTreeViewerEngine(),
        LineEndingBomFixerEngine(),
        BatchRenamePreviewEngine(),
        // Wave 1 PDF (5)
        PdfDrawSignEngine(context),
        PdfPageNumbersEngine(context),
        PdfExtractImagesEngine(context),
        PdfNupSheetEngine(context),
        MarkdownHtmlToPdfEngine(),
        // Wave 1 Security (3)
        PngSteganographyEngine(),
        FileAesEncryptorEngine(),
        PemCertInspectorEngine(),
    )
}
