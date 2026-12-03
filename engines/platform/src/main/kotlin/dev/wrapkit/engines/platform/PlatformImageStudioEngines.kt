package dev.wrapkit.engines.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.GeneratedArtifact
import dev.wrapkit.core.model.InspectorSection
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
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Non-destructive photo transform & filter studio (rotate, flip, aspect crop, tone filters).
 */
class ImageTransformAndFilterEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "image-studio",
        title = "Photo Transform & Filter",
        subtitle = "Rotate, flip, aspect-crop, and apply B&W/contrast tones offline",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.DESIGN),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-compressor", "image-blur-pixelate", "social-frame-studio"),
        keywords = persistentListOf("photo", "edit", "rotate", "flip", "crop", "filter", "noir"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "rotate",
                label = "Rotation",
                defaultKey = "0",
                choices = listOf(ChoiceItem("0", "0°"), ChoiceItem("90", "90°"), ChoiceItem("180", "180°"), ChoiceItem("270", "270°")),
            ),
            ToolOptionSpec.Toggle("flip_h", "Flip Horizontal", false),
            ToolOptionSpec.Choice(
                key = "aspect",
                label = "Crop Aspect",
                defaultKey = "original",
                choices = listOf(
                    ChoiceItem("original", "Original"),
                    ChoiceItem("1:1", "1:1 Square"),
                    ChoiceItem("4:5", "4:5 Portrait"),
                    ChoiceItem("16:9", "16:9 Wide"),
                ),
            ),
            ToolOptionSpec.Choice(
                key = "filter",
                label = "Tone Filter",
                defaultKey = "none",
                choices = listOf(
                    ChoiceItem("none", "Original"),
                    ChoiceItem("bw", "B&W Noir"),
                    ChoiceItem("contrast", "Punch Contrast"),
                    ChoiceItem("warm", "Warm Paper"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select an image to edit.")
        if (file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Selected file is not an image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No image selected.", "MISSING_IMAGE")
        val opts = single.options
        val rot = (opts["rotate"]?.toIntOrNull() ?: 0)
        val flipH = opts["flip_h"]?.toBooleanStrictOrNull() ?: false
        val aspect = opts["aspect"] ?: "original"
        val filter = opts["filter"] ?: "none"

        val tempSrc = context.workspace.allocateTempFile("edit_src", ".bin")
        single.file.copyToFile(tempSrc)
        context.checkCancelled()

        val (decoded, origDims) = SafeBitmapDecoder.decodeBounded(tempSrc, context.policy.maxImagePixels)
        val matrix = Matrix().apply {
            if (flipH) postScale(-1f, 1f)
            if (rot != 0) postRotate(rot.toFloat())
        }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()

        val targetRatio: Float? = when (aspect) {
            "1:1" -> 1f
            "4:5" -> 4f / 5f
            "16:9" -> 16f / 9f
            else -> null
        }
        val cropped = if (targetRatio != null) {
            val curRatio = rotated.width.toFloat() / rotated.height.toFloat()
            val (cw, ch) = if (curRatio > targetRatio) {
                (rotated.height * targetRatio).roundToInt() to rotated.height
            } else {
                rotated.width to (rotated.width / targetRatio).roundToInt()
            }
            val x = ((rotated.width - cw) / 2).coerceAtLeast(0)
            val y = ((rotated.height - ch) / 2).coerceAtLeast(0)
            val c = Bitmap.createBitmap(rotated, x, y, cw.coerceAtLeast(1), ch.coerceAtLeast(1))
            if (c !== rotated) rotated.recycle()
            c
        } else {
            rotated
        }

        val finalBmp = if (filter != "none") {
            val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val cm = ColorMatrix().apply {
                when (filter) {
                    "bw" -> setSaturation(0f)
                    "contrast" -> set(floatArrayOf(
                        1.25f, 0f, 0f, 0f, -24f,
                        0f, 1.25f, 0f, 0f, -24f,
                        0f, 0f, 1.25f, 0f, -24f,
                        0f, 0f, 0f, 1f, 0f,
                    ))
                    "warm" -> set(floatArrayOf(
                        1.08f, 0f, 0f, 0f, 8f,
                        0f, 1.02f, 0f, 0f, 2f,
                        0f, 0f, 0.90f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f,
                    ))
                }
            }
            val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
            canvas.drawBitmap(cropped, 0f, 0f, paint)
            cropped.recycle()
            out
        } else {
            cropped
        }

        val outFile = context.workspace.allocateTempFile("edited", ".png")
        FileOutputStream(outFile).use { finalBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val w = finalBmp.width
        val h = finalBmp.height
        finalBmp.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_edited.png",
                    mimeType = "image/png",
                    file = outFile,
                    byteSize = outFile.length(),
                ),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Original" to "${origDims.first}×${origDims.second}",
                    "Output" to "${w}×$h px",
                    "Filter" to filter.uppercase(Locale.US),
                ),
            ),
        )
    }
}

/**
 * Pixelates full image or sensitive strips (faces, top ID header, bottom footer, center band) offline.
 */
class ImageBlurPixelateEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "image-blur-pixelate",
        title = "Image Privacy Pixelate",
        subtitle = "Mask sensitive strips or full photos cleanly using irreversible block pixelation",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("exif-privacy", "image-studio"),
        keywords = persistentListOf("pixelate", "blur", "redact", "censor", "mask", "privacy", "face"),
        safetyNote = "Pixelation averages coarse blocks over original pixels before encoding a fresh PNG with metadata stripped.",
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "region",
                label = "Mask Region",
                defaultKey = "center",
                choices = listOf(
                    ChoiceItem("center", "Center Band (40%)"),
                    ChoiceItem("top", "Top Strip (30%)"),
                    ChoiceItem("bottom", "Bottom Strip (30%)"),
                    ChoiceItem("full", "Full Image"),
                ),
            ),
            ToolOptionSpec.IntSlider("block", "Block Size", min = 8, max = 48, step = 4, defaultValue = 20, unit = "px"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select an image to pixelate.")
        if (file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Selected file is not an image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No image provided.", "MISSING_IMAGE")
        val region = single.options["region"] ?: "center"
        val block = (single.options["block"]?.toIntOrNull() ?: 20).coerceIn(8, 64)

        val tempSrc = context.workspace.allocateTempFile("pix_src", ".bin")
        single.file.copyToFile(tempSrc)
        val (srcBmp, _) = SafeBitmapDecoder.decodeBounded(tempSrc, 16_000_000L)
        val mutable = srcBmp.copy(Bitmap.Config.ARGB_8888, true)
        if (srcBmp !== mutable) srcBmp.recycle()

        val w = mutable.width
        val h = mutable.height
        val yStart = when (region) {
            "top" -> 0
            "bottom" -> (h * 0.70f).roundToInt()
            "full" -> 0
            else -> (h * 0.30f).roundToInt()
        }
        val yEnd = when (region) {
            "top" -> (h * 0.30f).roundToInt()
            "bottom" -> h
            "full" -> h
            else -> (h * 0.70f).roundToInt()
        }

        val pixels = IntArray(w * h)
        mutable.getPixels(pixels, 0, w, 0, 0, w, h)

        var y = yStart
        while (y < yEnd) {
            context.checkCancelled()
            val bh = min(block, yEnd - y)
            var x = 0
            while (x < w) {
                val bw = min(block, w - x)
                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var aSum = 0L
                val count = bw * bh
                for (dy in 0 until bh) {
                    val rowOffset = (y + dy) * w + x
                    for (dx in 0 until bw) {
                        val c = pixels[rowOffset + dx]
                        aSum += (c ushr 24) and 0xFF
                        rSum += (c ushr 16) and 0xFF
                        gSum += (c ushr 8) and 0xFF
                        bSum += c and 0xFF
                    }
                }
                val avg = (((aSum / count).toInt() and 0xFF) shl 24) or
                    (((rSum / count).toInt() and 0xFF) shl 16) or
                    (((gSum / count).toInt() and 0xFF) shl 8) or
                    ((bSum / count).toInt() and 0xFF)
                for (dy in 0 until bh) {
                    val rowOffset = (y + dy) * w + x
                    for (dx in 0 until bw) {
                        pixels[rowOffset + dx] = avg
                    }
                }
                x += block
            }
            y += block
        }

        mutable.setPixels(pixels, 0, w, 0, 0, w, h)
        val outFile = context.workspace.allocateTempFile("pixelated", ".png")
        FileOutputStream(outFile).use { mutable.compress(Bitmap.CompressFormat.PNG, 100, it) }
        mutable.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_masked.png",
                    mimeType = "image/png",
                    file = outFile,
                    byteSize = outFile.length(),
                ),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Region" to region.uppercase(Locale.US),
                    "Block" to "${block}px",
                    "EXIF" to "Stripped",
                ),
            ),
        )
    }
}

/**
 * Batch compresses & optimizes multiple selected images locally.
 */
class BatchImageOptimizeEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "batch-image-optimize",
        title = "Batch Image Optimizer",
        subtitle = "Compress & resize dozens of local photos in one offline run",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-compressor", "image-resizer", "images-to-pdf"),
        keywords = persistentListOf("batch", "compress", "optimize", "multiple", "images"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("quality", "Quality", min = 40, max = 95, step = 5, defaultValue = 80, unit = "%"),
            ToolOptionSpec.Choice(
                key = "format",
                label = "Output Format",
                defaultKey = "webp",
                choices = listOf(ChoiceItem("webp", "WebP"), ChoiceItem("jpg", "JPEG")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val files = when (input) {
            is ToolInput.MultiFile -> input.files
            is ToolInput.SingleFile -> listOf(input.file)
            else -> emptyList()
        }
        if (files.isEmpty()) return ValidationResult.Invalid("Select one or more images.")
        if (files.any { it.detectedType != WrapKitFileType.IMAGE }) {
            return ValidationResult.Invalid("All selected files must be images.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val files = when (input) {
            is ToolInput.MultiFile -> input.files
            is ToolInput.SingleFile -> listOf(input.file)
            else -> return ToolResult.Failure("No images provided.", "MISSING_IMAGES")
        }
        val opts = when (input) {
            is ToolInput.MultiFile -> input.options
            is ToolInput.SingleFile -> input.options
            else -> emptyMap()
        }
        val quality = (opts["quality"]?.toIntOrNull() ?: 80).coerceIn(40, 95)
        val (fmt, ext) = SafeBitmapDecoder.compressFormatFor(opts["format"] ?: "webp")
        val mime = SafeBitmapDecoder.mimeForExt(ext)

        val artifacts = mutableListOf<GeneratedArtifact>()
        var totalIn = 0L
        var totalOut = 0L

        files.forEachIndexed { idx, img ->
            context.checkCancelled()
            context.progress.report((idx + 1).toFloat() / files.size, "Optimizing ${img.displayName}")
            val tempIn = context.workspace.allocateTempFile("batch_in_$idx", ".bin")
            img.copyToFile(tempIn)
            totalIn += tempIn.length()

            val (bmp, _) = SafeBitmapDecoder.decodeBounded(tempIn, 12_000_000L)
            val outFile = context.workspace.allocateTempFile("batch_out_$idx", ".$ext")
            FileOutputStream(outFile).use { bmp.compress(fmt, quality, it) }
            bmp.recycle()
            totalOut += outFile.length()

            artifacts += GeneratedArtifact(
                suggestedFileName = "${img.displayName.substringBeforeLast('.')}_opt.$ext",
                mimeType = mime,
                file = outFile,
                byteSize = outFile.length(),
            )
        }

        val savedPct = if (totalIn > 0) ((1.0 - totalOut.toDouble() / totalIn) * 100.0) else 0.0
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = artifacts,
                headline = "Optimized ${artifacts.size} images (${formatBytes(totalIn)} -> ${formatBytes(totalOut)})",
                details = listOf(
                    MetricItem("Count", "${artifacts.size}"),
                    MetricItem("Saved", "${"%.1f".format(savedPct)}%"),
                ),
            ),
        )
    }
}

/**
 * Extracts dominant quantized color swatches (HEX + RGB + share %) from any local image.
 */
class ImagePaletteExtractorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "image-palette-extractor",
        title = "Palette from Image",
        subtitle = "Extract dominant color swatches (HEX & RGB) from photos offline",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("color-contrast-checker", "css-gradient-generator"),
        keywords = persistentListOf("palette", "colors", "dominant", "extract", "hex", "swatch", "image"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select an image to analyze.")
        if (file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Selected file is not an image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No image selected.", "MISSING_IMAGE")
        val tempFile = context.workspace.allocateTempFile("palette_src", ".bin")
        single.file.copyToFile(tempFile)
        val (bmp, origDims) = SafeBitmapDecoder.decodeBounded(tempFile, 250_000L)
        context.checkCancelled()

        // 5-bit per channel histogram bucket quantization -> pick 6 separated dominant buckets
        val bucketCounts = HashMap<Int, Int>()
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        bmp.recycle()

        var sampled = 0
        for (px in pixels) {
            if (((px ushr 24) and 0xFF) < 128) continue
            val r = (px ushr 16) and 0xF0
            val g = (px ushr 8) and 0xF0
            val b = px and 0xF0
            val key = (r shl 16) or (g shl 8) or b
            bucketCounts[key] = (bucketCounts[key] ?: 0) + 1
            sampled++
        }

        val sorted = bucketCounts.entries.sortedByDescending { it.value }
        val chosen = mutableListOf<Map.Entry<Int, Int>>()
        for (entry in sorted) {
            val r1 = (entry.key ushr 16) and 0xFF
            val g1 = (entry.key ushr 8) and 0xFF
            val b1 = entry.key and 0xFF
            val distinct = chosen.all { c ->
                val r2 = (c.key ushr 16) and 0xFF
                val g2 = (c.key ushr 8) and 0xFF
                val b2 = c.key and 0xFF
                kotlin.math.abs(r1 - r2) + kotlin.math.abs(g1 - g2) + kotlin.math.abs(b1 - b2) >= 75
            }
            if (distinct) {
                chosen += entry
                if (chosen.size >= 6) break
            }
        }
        val entries = chosen.mapIndexed { idx, e ->
            val r = ((e.key ushr 16) and 0xFF) + 8
            val g = ((e.key ushr 8) and 0xFF) + 8
            val b = (e.key and 0xFF) + 8
            val hex = String.format(Locale.US, "#%02X%02X%02X", r.coerceAtMost(255), g.coerceAtMost(255), b.coerceAtMost(255))
            val share = if (sampled > 0) (e.value * 100.0 / sampled) else 0.0
            "Swatch #${idx + 1}" to "$hex  ·  rgb($r, $g, $b)  ·  ~${"%.1f".format(share)}%"
        }.ifEmpty { listOf("Palette" to "Opaque pixels not found") }

        val hexSummary = chosen.joinToString(", ") { e ->
            val r = (((e.key ushr 16) and 0xFF) + 8).coerceAtMost(255)
            val g = (((e.key ushr 8) and 0xFF) + 8).coerceAtMost(255)
            val b = ((e.key and 0xFF) + 8).coerceAtMost(255)
            String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        }

        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "DOMINANT COLOR PALETTE",
                sections = listOf(
                    InspectorSection("SOURCE", listOf("Image" to "${single.file.displayName} (${origDims.first}×${origDims.second})")),
                    InspectorSection("TOP SWATCHES", entries),
                ),
                rawSummaryText = hexSummary.ifEmpty { single.file.displayName },
            ),
        )
    }
}

/**
 * Frames photos/screenshots onto social media aspect ratios with Tactile Studio backgrounds and borders.
 */
class SocialImageFramingEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "social-frame-studio",
        title = "Social Screenshot Studio",
        subtitle = "Frame screenshots & photos into 1:1, 4:5, 9:16, or 16:9 social studio presets",
        primaryCategory = ToolCategory.SOCIAL,
        categories = persistentSetOf(ToolCategory.SOCIAL, ToolCategory.DESIGN, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("image-studio", "image-palette-extractor"),
        keywords = persistentListOf("social", "screenshot", "studio", "instagram", "story", "frame", "mockup"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "preset",
                label = "Canvas Preset",
                defaultKey = "square",
                choices = listOf(
                    ChoiceItem("square", "Square 1080×1080"),
                    ChoiceItem("portrait", "IG Portrait 1080×1350"),
                    ChoiceItem("story", "Story 1080×1920"),
                    ChoiceItem("wide", "Wide 1600×900"),
                ),
            ),
            ToolOptionSpec.Choice(
                key = "backdrop",
                label = "Studio Backdrop",
                defaultKey = "paper",
                choices = listOf(
                    ChoiceItem("paper", "Warm Paper"),
                    ChoiceItem("obsidian", "Obsidian Ink"),
                    ChoiceItem("yellow", "Studio Yellow"),
                    ChoiceItem("pine", "Botanical Pine"),
                ),
            ),
            ToolOptionSpec.IntSlider("padding", "Padding", min = 24, max = 140, step = 12, defaultValue = 72, unit = "px"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select an image or screenshot to frame.")
        if (file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Selected file is not an image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No image selected.", "MISSING_IMAGE")
        val opts = single.options
        val (cw, ch) = when (opts["preset"] ?: "square") {
            "portrait" -> 1080 to 1350
            "story" -> 1080 to 1920
            "wide" -> 1600 to 900
            else -> 1080 to 1080
        }
        val bgColor = when (opts["backdrop"] ?: "paper") {
            "obsidian" -> Color.parseColor("#14161A")
            "yellow" -> Color.parseColor("#FFD84D")
            "pine" -> Color.parseColor("#215A44")
            else -> Color.parseColor("#F5F2EB")
        }
        val pad = (opts["padding"]?.toIntOrNull() ?: 72).toFloat()

        val tempSrc = context.workspace.allocateTempFile("social_src", ".bin")
        single.file.copyToFile(tempSrc)
        val (bmp, _) = SafeBitmapDecoder.decodeBounded(tempSrc, 12_000_000L)

        val outBmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawColor(bgColor)

        val maxInnerW = cw - pad * 2f
        val maxInnerH = ch - pad * 2f
        val scale = min(maxInnerW / bmp.width.toFloat(), maxInnerH / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = (cw - drawW) / 2f
        val top = (ch - drawH) / 2f
        val rect = RectF(left, top, left + drawW, top + drawH)

        // Tactile hard shadow + crisp stroke border matching WrapKit aesthetic
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#14161A") }
        val shadowRect = RectF(rect.left + 8f, rect.top + 8f, rect.right + 8f, rect.bottom + 8f)
        canvas.drawRoundRect(shadowRect, 20f, 20f, shadowPaint)

        val clipPath = android.graphics.Path().apply { addRoundRect(rect, 20f, 20f, android.graphics.Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(bmp, null, rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        canvas.restore()

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.parseColor("#14161A")
        }
        canvas.drawRoundRect(rect, 20f, 20f, borderPaint)
        bmp.recycle()

        val outFile = context.workspace.allocateTempFile("social_framed", ".png")
        FileOutputStream(outFile).use { outBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        outBmp.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact(
                    suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_framed.png",
                    mimeType = "image/png",
                    file = outFile,
                    byteSize = outFile.length(),
                ),
                widthPx = cw,
                heightPx = ch,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf(
                    "Canvas" to "${cw}×$ch px",
                    "Backdrop" to (opts["backdrop"] ?: "paper").uppercase(Locale.US),
                ),
            ),
        )
    }
}
