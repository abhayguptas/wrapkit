package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.GeneratedArtifact
import dev.wrapkit.core.model.MetricItem
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOptionSpec
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object SafeBitmapDecoder {
    fun decodeBounded(sourceFile: File, maxPixels: Long): Pair<Bitmap, Pair<Int, Int>> {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOpts)
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        require(origW > 0 && origH > 0) { "File is not a readable image." }

        val totalPixels = origW.toLong() * origH.toLong()
        var sampleSize = 1
        if (totalPixels > maxPixels) {
            val ratio = sqrt(totalPixels.toDouble() / maxPixels.toDouble())
            while (sampleSize * 2 <= ratio.roundToInt()) {
                sampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Unable to decode image bitmap.")
        return bitmap to (origW to origH)
    }

    fun compressFormatFor(key: String): Pair<Bitmap.CompressFormat, String> = when (key.lowercase()) {
        "png" -> Bitmap.CompressFormat.PNG to "png"
        "webp" -> {
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            fmt to "webp"
        }
        else -> Bitmap.CompressFormat.JPEG to "jpg"
    }

    fun mimeForExt(ext: String): String = when (ext) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }
}

class ImageCompressorEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "image-compressor",
        title = "Image Compressor",
        subtitle = "Shrink JPEG and WebP file size with live preview and dimension cap",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-resizer", "image-converter", "exif-privacy"),
        keywords = persistentListOf("compress", "shrink", "image", "jpg", "webp", "size"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("quality", "Quality", min = 10, max = 100, step = 5, defaultValue = 75, unit = "%"),
            ToolOptionSpec.Choice(
                key = "format",
                label = "Format",
                defaultKey = "webp",
                choices = listOf(
                    ChoiceItem("webp", "WebP (Smallest)"),
                    ChoiceItem("jpg", "JPEG (Universal)"),
                ),
            ),
            ToolOptionSpec.IntSlider("maxDimension", "Max Edge", min = 512, max = 4096, step = 256, defaultValue = 2048, unit = "px"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateSingleImageInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select an image file.", "MISSING_IMAGE")
        val opts = single.options
        val quality = (opts["quality"]?.toIntOrNull() ?: 75).coerceIn(10, 100)
        val maxDim = (opts["maxDimension"]?.toIntOrNull() ?: 2048).coerceIn(256, 4096)
        val (compressFormat, ext) = SafeBitmapDecoder.compressFormatFor(opts["format"] ?: "webp")

        val srcTemp = context.workspace.allocateTempFile("img_src", ".bin")
        single.file.copyToFile(srcTemp)
        context.checkCancelled()

        val (decoded, _) = SafeBitmapDecoder.decodeBounded(srcTemp, context.policy.maxImagePixels)
        val scaled = scaleIfExceeds(decoded, maxDim)
        if (scaled !== decoded) decoded.recycle()

        val outFile = context.workspace.allocateTempFile("compressed", ".$ext")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(compressFormat, quality, fos)
        }
        val outW = scaled.width
        val outH = scaled.height
        scaled.recycle()

        val outSize = outFile.length()
        val savedPct = if (single.file.byteSize > 0) {
            ((1.0 - outSize.toDouble() / single.file.byteSize.toDouble()) * 100.0).roundToInt()
        } else 0

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_compressed.$ext",
                    mimeType = SafeBitmapDecoder.mimeForExt(ext),
                    file = outFile,
                    byteSize = outSize,
                ),
                widthPx = outW,
                heightPx = outH,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Original Size" to formatBytes(single.file.byteSize),
                    "Compressed Size" to formatBytes(outSize),
                    "Savings" to "$savedPct%",
                    "Dimensions" to "${outW}×${outH} px",
                ),
            ),
        )
    }

    private fun scaleIfExceeds(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val factor = maxDim.toDouble() / longest.toDouble()
        val w = (bitmap.width * factor).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * factor).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}

class ImageResizerEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "image-resizer",
        title = "Image Resizer",
        subtitle = "Resize by percentage or exact width/height with aspect-ratio lock",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-compressor", "image-converter"),
        keywords = persistentListOf("resize", "scale", "dimensions", "pixels", "width", "height"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("scalePct", "Scale Percentage", min = 10, max = 200, step = 5, defaultValue = 50, unit = "%"),
            ToolOptionSpec.TextField("targetWidth", "Exact Width px (optional)", placeholder = "Leave empty to use %"),
            ToolOptionSpec.Choice(
                key = "format",
                label = "Output Format",
                defaultKey = "png",
                choices = listOf(
                    ChoiceItem("png", "PNG"),
                    ChoiceItem("jpg", "JPEG"),
                    ChoiceItem("webp", "WebP"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateSingleImageInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select an image file.", "MISSING_IMAGE")
        val opts = single.options
        val scalePct = (opts["scalePct"]?.toIntOrNull() ?: 50).coerceIn(10, 200)
        val exactW = opts["targetWidth"]?.trim()?.toIntOrNull()?.coerceIn(16, 8192)
        val (compressFormat, ext) = SafeBitmapDecoder.compressFormatFor(opts["format"] ?: "png")

        val srcTemp = context.workspace.allocateTempFile("resize_src", ".bin")
        single.file.copyToFile(srcTemp)
        context.checkCancelled()

        val (decoded, origDims) = SafeBitmapDecoder.decodeBounded(srcTemp, context.policy.maxImagePixels)
        val targetW: Int
        val targetH: Int
        if (exactW != null) {
            targetW = exactW
            targetH = ((exactW.toDouble() / decoded.width.toDouble()) * decoded.height).roundToInt().coerceAtLeast(1)
        } else {
            targetW = (decoded.width * scalePct / 100.0).roundToInt().coerceAtLeast(1)
            targetH = (decoded.height * scalePct / 100.0).roundToInt().coerceAtLeast(1)
        }

        val resized = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (resized !== decoded) decoded.recycle()

        val outFile = context.workspace.allocateTempFile("resized", ".$ext")
        FileOutputStream(outFile).use { fos ->
            resized.compress(compressFormat, 92, fos)
        }
        resized.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_${targetW}x${targetH}.$ext",
                    mimeType = SafeBitmapDecoder.mimeForExt(ext),
                    file = outFile,
                    byteSize = outFile.length(),
                ),
                widthPx = targetW,
                heightPx = targetH,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Original" to "${origDims.first}×${origDims.second} px",
                    "Resized" to "${targetW}×${targetH} px",
                    "Output Size" to formatBytes(outFile.length()),
                ),
            ),
        )
    }
}

class ImageConverterEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "image-converter",
        title = "Image Converter",
        subtitle = "Convert locally between PNG, JPEG, and WebP formats",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-compressor", "image-resizer", "images-to-pdf"),
        keywords = persistentListOf("convert", "png", "jpeg", "jpg", "webp"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "format",
                label = "Convert To",
                defaultKey = "png",
                choices = listOf(
                    ChoiceItem("png", "PNG (Lossless)"),
                    ChoiceItem("jpg", "JPEG"),
                    ChoiceItem("webp", "WebP"),
                ),
            ),
            ToolOptionSpec.IntSlider("quality", "Quality (JPEG/WebP)", min = 50, max = 100, step = 5, defaultValue = 90, unit = "%"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateSingleImageInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select an image file.", "MISSING_IMAGE")
        val quality = (single.options["quality"]?.toIntOrNull() ?: 90).coerceIn(50, 100)
        val (fmt, ext) = SafeBitmapDecoder.compressFormatFor(single.options["format"] ?: "png")

        val srcTemp = context.workspace.allocateTempFile("conv_src", ".bin")
        single.file.copyToFile(srcTemp)
        context.checkCancelled()

        val (decoded, _) = SafeBitmapDecoder.decodeBounded(srcTemp, context.policy.maxImagePixels)
        val outFile = context.workspace.allocateTempFile("converted", ".$ext")
        FileOutputStream(outFile).use { fos ->
            decoded.compress(fmt, quality, fos)
        }
        val w = decoded.width
        val h = decoded.height
        decoded.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}.$ext",
                    mimeType = SafeBitmapDecoder.mimeForExt(ext),
                    file = outFile,
                    byteSize = outFile.length(),
                ),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Target Format" to ext.uppercase(),
                    "Dimensions" to "${w}×${h} px",
                    "Output Size" to formatBytes(outFile.length()),
                ),
            ),
        )
    }
}

class ExifPrivacyEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "exif-privacy",
        title = "EXIF Viewer & Stripper",
        subtitle = "Inspect camera/GPS/device metadata and strip sensitive tags cleanly",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        isSensitive = true,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-compressor", "file-inspector"),
        keywords = persistentListOf("exif", "gps", "location", "metadata", "privacy", "remove"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("preserveOrientation", "Keep display rotation only", true),
        ),
    )

    private val inspectedTags = listOf(
        ExifInterface.TAG_MAKE to "Camera Make",
        ExifInterface.TAG_MODEL to "Device Model",
        ExifInterface.TAG_DATETIME_ORIGINAL to "Capture Time",
        ExifInterface.TAG_GPS_LATITUDE to "GPS Latitude",
        ExifInterface.TAG_GPS_LONGITUDE to "GPS Longitude",
        ExifInterface.TAG_SOFTWARE to "Software",
        ExifInterface.TAG_LENS_MODEL to "Lens",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateSingleImageInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select an image file.", "MISSING_IMAGE")
        val keepOrientation = single.options["preserveOrientation"] != "false"
        val srcTemp = context.workspace.allocateTempFile("exif_src", ".bin")
        single.file.copyToFile(srcTemp)
        context.checkCancelled()

        val foundMetadata = mutableListOf<Pair<String, String>>()
        var orientation = ExifInterface.ORIENTATION_NORMAL
        runCatching {
            val exif = ExifInterface(srcTemp.absolutePath)
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            for ((tag, label) in inspectedTags) {
                exif.getAttribute(tag)?.takeIf { it.isNotBlank() }?.let { foundMetadata += label to it }
            }
            exif.latLong?.let { latLng ->
                foundMetadata += "Coordinates" to "${"%.5f".format(latLng[0])}, ${"%.5f".format(latLng[1])}"
            }
        }

        // Re-encode clean pixel buffer without EXIF/XMP/IPTC chunks for guaranteed metadata removal
        val (decoded, _) = SafeBitmapDecoder.decodeBounded(srcTemp, context.policy.maxImagePixels)
        val outExt = if (single.file.displayName.endsWith(".png", true)) "png" else "jpg"
        val (fmt, ext) = SafeBitmapDecoder.compressFormatFor(outExt)
        val cleanFile = context.workspace.allocateTempFile("exif_clean", ".$ext")
        FileOutputStream(cleanFile).use { fos ->
            decoded.compress(fmt, 95, fos)
        }
        val w = decoded.width
        val h = decoded.height
        decoded.recycle()

        if (keepOrientation && ext == "jpg" && orientation != ExifInterface.ORIENTATION_NORMAL) {
            runCatching {
                val outExif = ExifInterface(cleanFile.absolutePath)
                outExif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                outExif.saveAttributes()
            }
        }

        val summary = if (foundMetadata.isEmpty()) {
            listOf("Metadata Found" to "None (Clean copy generated)")
        } else {
            listOf("Status" to "Stripped ${foundMetadata.size} metadata field(s)") + foundMetadata
        }

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_clean.$ext",
                    mimeType = SafeBitmapDecoder.mimeForExt(ext),
                    file = cleanFile,
                    byteSize = cleanFile.length(),
                ),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = summary,
            ),
        )
    }
}

private fun validateSingleImageInput(input: ToolInput, policy: ResourcePolicy): ValidationResult {
    val file = (input as? ToolInput.SingleFile)?.file
        ?: return ValidationResult.Invalid("Select an image file.")
    if (file.detectedType != WrapKitFileType.IMAGE) {
        return ValidationResult.Invalid("Selected file does not look like a supported raster image.")
    }
    if (file.byteSize > policy.maxInputBytes) {
        return ValidationResult.Invalid("Image exceeds size limit.")
    }
    return ValidationResult.Valid
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${"%.2f".format(bytes / (1024.0 * 1024.0))} MB"
    bytes >= 1024 -> "${"%.1f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}
