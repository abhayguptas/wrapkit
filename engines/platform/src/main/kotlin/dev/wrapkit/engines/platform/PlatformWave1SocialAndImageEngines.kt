package dev.wrapkit.engines.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.caverock.androidsvg.SVG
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
import dev.wrapkit.core.security.MarkupSanitizer
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Splits an image cleanly into 3x1, 3x2, 3x3 Instagram grid tiles or seamless swipe carousel panels. */
class SocialGridSplitterEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "social-grid-splitter",
        title = "Social 3×3 Grid & Carousel",
        subtitle = "Slice a high-res photo into crisp 3×3 grid squares or multi-slide carousel panes",
        primaryCategory = ToolCategory.SOCIAL,
        categories = persistentSetOf(ToolCategory.SOCIAL, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.ZIP,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Grids & Layouts",
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("social-frame-studio", "social-safe-zone"),
        keywords = persistentListOf("grid", "instagram", "3x3", "carousel", "split", "tiles"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "layout",
                label = "Grid Layout",
                defaultKey = "3x3",
                choices = listOf(
                    ChoiceItem("3x3", "3 × 3 Profile Grid (9 tiles)"),
                    ChoiceItem("3x2", "3 × 2 Banner Grid (6 tiles)"),
                    ChoiceItem("3x1", "3 × 1 Banner Row (3 tiles)"),
                    ChoiceItem("carousel_4", "4-Slide Seamless Carousel"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select an image to slice.")
        if (single.file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Select a valid PNG/JPEG/WebP image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Select an image.", "MISSING_IMAGE")
        val tempIn = context.workspace.allocateTempFile("grid_src", ".img")
        single.file.copyToFile(tempIn)
        val (src, _) = try {
            SafeBitmapDecoder.decodeBounded(tempIn, context.policy.maxImagePixels)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            return ToolResult.Failure("Could not decode image: ${e.message}", "IMAGE_DECODE_ERR")
        }

        val layout = single.options["layout"] ?: "3x3"
        val (cols, rows) = when (layout) {
            "3x1" -> 3 to 1
            "3x2" -> 3 to 2
            "carousel_4" -> 4 to 1
            else -> 3 to 3
        }

        val base = single.file.displayName.substringBeforeLast('.')
        val zipFile = context.workspace.allocateTempFile("${base}_grid", ".zip")
        val tileFiles = mutableListOf<GeneratedArtifact>()
        try {
            val tileW = (src.width / cols).coerceAtLeast(1)
            val tileH = (src.height / rows).coerceAtLeast(1)
            ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zos ->
                var index = 1
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        context.checkCancelled()
                        val tile = Bitmap.createBitmap(src, c * tileW, r * tileH, tileW, tileH)
                        val name = "${base}_tile_${index}_r${r + 1}c${c + 1}.png"
                        val tileFile = context.workspace.allocateTempFile("tile_$index", ".png")
                        FileOutputStream(tileFile).use { fos -> tile.compress(Bitmap.CompressFormat.PNG, 100, fos) }
                        tile.recycle()
                        zos.putNextEntry(ZipEntry(name))
                        tileFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                        tileFiles += GeneratedArtifact(name, "image/png", tileFile, tileFile.length())
                        index++
                    }
                }
            }
        } finally {
            src.recycle()
        }

        val artifacts = listOf(GeneratedArtifact("${base}_${layout}_tiles.zip", "application/zip", zipFile, zipFile.length())) + tileFiles
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = artifacts,
                headline = "Sliced into ${cols * rows} crisp PNG tiles + ZIP bundle",
                details = listOf(MetricItem("Grid", "$cols × $rows"), MetricItem("Tiles", "${tileFiles.size}")),
            ),
        )
    }
}

/** Previews TikTok, Instagram Reels, or YouTube Shorts UI chrome safe zones on an image frame. */
class SocialSafeZoneEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "social-safe-zone",
        title = "Reels & Shorts Safe-Zone",
        subtitle = "Check whether UI buttons and captions cover key text on vertical 9:16 covers",
        primaryCategory = ToolCategory.SOCIAL,
        categories = persistentSetOf(ToolCategory.SOCIAL, ToolCategory.DESIGN),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Grids & Layouts",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("safe zone", "reels", "shorts", "tiktok", "overlay", "vertical"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "platform",
                label = "Platform Chrome Guide",
                defaultKey = "reels",
                choices = listOf(
                    ChoiceItem("reels", "Instagram Reels"),
                    ChoiceItem("shorts", "YouTube Shorts"),
                    ChoiceItem("tiktok", "TikTok UI"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select an image or cover thumbnail.")
        if (single.file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Select a valid image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Select an image.", "MISSING_IMAGE")
        val tempIn = context.workspace.allocateTempFile("sz_in", ".img")
        single.file.copyToFile(tempIn)
        val (src, _) = SafeBitmapDecoder.decodeBounded(tempIn, 16_000_000L)
        val outBmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawBitmap(src, 0f, 0f, null)
        src.recycle()

        val w = outBmp.width.toFloat()
        val h = outBmp.height.toFloat()
        val dangerFill = Paint().apply { color = Color.argb(95, 200, 62, 52) }
        val safeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 56, 161, 105)
            style = Paint.Style.STROKE
            strokeWidth = max(3f, w * 0.004f)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = max(24f, w * 0.03f)
            isFakeBoldText = true
        }
        val platform = single.options["platform"] ?: "reels"
        val bottomPct = if (platform == "shorts") 0.25f else 0.28f
        val topPct = 0.13f
        val rightEdge = w * 0.84f

        canvas.drawRect(0f, 0f, w, h * topPct, dangerFill)
        canvas.drawRect(0f, h * (1f - bottomPct), w, h, dangerFill)
        canvas.drawRect(rightEdge, h * topPct, w, h * (1f - bottomPct), dangerFill)
        canvas.drawRect(w * 0.04f, h * topPct, rightEdge, h * (1f - bottomPct), safeStroke)
        canvas.drawText("SAFE TEXT AREA (${platform.uppercase()})", w * 0.06f, h * topPct + labelPaint.textSize * 1.4f, labelPaint)

        val outFile = context.workspace.allocateTempFile("safezone", ".png")
        FileOutputStream(outFile).use { outBmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        val finalW = outBmp.width
        val finalH = outBmp.height
        outBmp.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_safezone.png", "image/png", outFile, outFile.length()),
                widthPx = finalW,
                heightPx = finalH,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf("Platform" to platform.uppercase(), "Safe Box" to "Green Center"),
            ),
        )
    }
}

/** Sanitizes SVG XML via MarkupSanitizer and rasterizes it cleanly to crisp PNG using Apache-2.0 AndroidSVG. */
class SvgToPngEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "svg-to-png",
        title = "SVG to PNG Rasterizer",
        subtitle = "Sanitize SVG markup cleanly and render crisp transparent PNGs up to 4× scale",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.DESIGN),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.SVG, WrapKitFileType.TEXT, WrapKitFileType.XML),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Convert & Icons",
        acceptsFiles = true,
        supportsManualText = true,
        relatedToolIds = persistentListOf("svg-sanitizer", "app-icon-favicon-pack"),
        keywords = persistentListOf("svg", "png", "rasterize", "vector", "export", "transparent"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "scale",
                label = "Scale Multiplier",
                defaultKey = "2",
                choices = listOf(
                    ChoiceItem("1", "1× Native (or 512px)"),
                    ChoiceItem("2", "2× Retina"),
                    ChoiceItem("4", "4× Print Crisp"),
                ),
            ),
            ToolOptionSpec.Toggle("white_bg", "Fill white background (off = transparent)", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult = when (input) {
        is ToolInput.SingleFile -> ValidationResult.Valid
        is ToolInput.Text -> if (input.text.isBlank()) ValidationResult.Invalid("Select an .svg file or paste SVG markup.") else ValidationResult.Valid
        else -> ValidationResult.Invalid("Select an SVG file or paste SVG code.")
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.ImagePreviewResult> {
        val opts = when (input) {
            is ToolInput.SingleFile -> input.options
            is ToolInput.Text -> input.options
            else -> emptyMap()
        }
        val rawSvg = when (input) {
            is ToolInput.SingleFile -> input.file.openBytes().decodeToString()
            is ToolInput.Text -> input.text
            else -> return ToolResult.Failure("No SVG provided.", "MISSING_SVG")
        }
        if (rawSvg.length > context.policy.maxTextChars) return ToolResult.Failure("SVG exceeds character limit.", "SVG_TOO_LARGE")

        val sanitized = MarkupSanitizer.sanitize(rawSvg)
        val svg = try {
            SVG.getFromString(sanitized.sanitizedMarkup)
        } catch (e: Exception) {
            return ToolResult.Failure("Malformed SVG vector markup: ${e.message}", "SVG_PARSE_ERR")
        }

        val scale = (opts["scale"]?.toIntOrNull() ?: 2).coerceIn(1, 4)
        val natW = svg.documentWidth.takeIf { it > 1f } ?: 512f
        val natH = svg.documentHeight.takeIf { it > 1f } ?: 512f
        val outW = (natW * scale).roundToInt().coerceIn(32, 4096)
        val outH = (natH * scale).roundToInt().coerceIn(32, 4096)
        svg.documentWidth = outW.toFloat()
        svg.documentHeight = outH.toFloat()

        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (opts["white_bg"]?.toBooleanStrictOrNull() == true) canvas.drawColor(Color.WHITE)
        svg.renderToCanvas(canvas)

        val outFile = context.workspace.allocateTempFile("svg_raster", ".png")
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val stripped = sanitized.removedScriptsCount + sanitized.removedEventHandlersCount +
            sanitized.removedExternalRefsCount + sanitized.removedForeignObjectsCount
        val baseName = (input as? ToolInput.SingleFile)?.file?.displayName?.substringBeforeLast('.') ?: "vector"
        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact("${baseName}_${outW}x${outH}.png", "image/png", outFile, outFile.length()),
                widthPx = outW,
                heightPx = outH,
                originalBytes = (input as? ToolInput.SingleFile)?.file?.byteSize,
                metadataEntries = listOf(
                    "Scale" to "${scale}x",
                    "Sanitizer Strips" to "$stripped",
                ),
            ),
        )
    }
}

/** Generates Android launcher mipmap PNGs + Play Store 512px + web favicon PNG bundle in a single ZIP. */
class AppIconFaviconPackEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "app-icon-favicon-pack",
        title = "App Icon & Favicon Pack Gen",
        subtitle = "Generate Android mipmap densities (mdpi..xxxhdpi), 512px store icon & favicons",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.DESIGN, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.ZIP,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Convert & Icons",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("icon", "mipmap", "favicon", "launcher", "android", "512"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a square 512×512+ PNG logo.")
        if (single.file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Select an image file.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing image.", "MISSING_IMG")
        val tempIn = context.workspace.allocateTempFile("icon_src", ".img")
        single.file.copyToFile(tempIn)
        val (src, _) = SafeBitmapDecoder.decodeBounded(tempIn, context.policy.maxImagePixels)

        val targets = listOf(
            "android/mipmap-mdpi/ic_launcher.png" to 48,
            "android/mipmap-hdpi/ic_launcher.png" to 72,
            "android/mipmap-xhdpi/ic_launcher.png" to 96,
            "android/mipmap-xxhdpi/ic_launcher.png" to 144,
            "android/mipmap-xxxhdpi/ic_launcher.png" to 192,
            "store/playstore-icon-512.png" to 512,
            "web/favicon-16x16.png" to 16,
            "web/favicon-32x32.png" to 32,
            "web/apple-touch-icon-180x180.png" to 180,
            "web/pwa-icon-192x192.png" to 192,
            "web/pwa-icon-512x512.png" to 512,
        )
        val zipFile = context.workspace.allocateTempFile("icon_pack", ".zip")
        try {
            ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zos ->
                targets.forEach { (entryPath, dim) ->
                    context.checkCancelled()
                    val scaled = Bitmap.createScaledBitmap(src, dim, dim, true)
                    zos.putNextEntry(ZipEntry(entryPath))
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, zos)
                    zos.closeEntry()
                    scaled.recycle()
                }
            }
        } finally {
            src.recycle()
        }
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("wrapkit_icon_pack.zip", "application/zip", zipFile, zipFile.length())),
                headline = "Generated ${targets.size} Android & Web icon densities",
                details = listOf(MetricItem("Files", "${targets.size}"), MetricItem("ZIP Size", formatBytes(zipFile.length()))),
            ),
        )
    }
}

/** Stitches multiple photos into a long vertical strip, horizontal strip, or 2x2 photo collage. */
class ImageCollageStitchEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "image-collage-stitch",
        title = "Photo Stitch & Grid Collage",
        subtitle = "Combine multiple screenshots vertically, horizontally, or in a 2×2 collage",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.SOCIAL),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Edit & Stitch",
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("stitch", "collage", "long screenshot", "combine", "grid"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "layout",
                label = "Layout",
                defaultKey = "vertical",
                choices = listOf(
                    ChoiceItem("vertical", "Vertical Long Screenshot"),
                    ChoiceItem("horizontal", "Side-by-Side Horizontal"),
                    ChoiceItem("grid2x2", "2 × 2 Grid Collage"),
                ),
            ),
            ToolOptionSpec.IntSlider("gap", "Gap Spacing (px)", 0, 48, defaultValue = 12),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val multi = input as? ToolInput.MultiFile
            ?: return ValidationResult.Invalid("Select 2 or more images to stitch.")
        if (multi.files.size < 2) return ValidationResult.Invalid("Pick at least 2 images.")
        if (multi.files.size > 12) return ValidationResult.Invalid("Select up to 12 images at once.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.ImagePreviewResult> {
        val multi = input as? ToolInput.MultiFile ?: return ToolResult.Failure("Multiple images required.", "MISSING_MULTI")
        val layout = multi.options["layout"] ?: "vertical"
        val gap = (multi.options["gap"]?.toIntOrNull() ?: 12).coerceIn(0, 64)
        val decoded = mutableListOf<Bitmap>()
        try {
            val perImgCap = (context.policy.maxImagePixels / multi.files.size.coerceAtLeast(1)).coerceAtLeast(2_000_000L)
            multi.files.forEachIndexed { idx, srcFile ->
                context.checkCancelled()
                val tmp = context.workspace.allocateTempFile("stitch_$idx", ".img")
                srcFile.copyToFile(tmp)
                decoded += SafeBitmapDecoder.decodeBounded(tmp, perImgCap).first
            }

            val outBmp = when (layout) {
                "horizontal" -> stitchHorizontal(decoded, gap)
                "grid2x2" -> stitchGrid(decoded.take(4), gap)
                else -> stitchVertical(decoded, gap)
            }
            val outFile = context.workspace.allocateTempFile("stitched", ".png")
            FileOutputStream(outFile).use { outBmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            val w = outBmp.width
            val h = outBmp.height
            outBmp.recycle()

            return ToolResult.Success(
                ToolOutput.ImagePreviewResult(
                    artifact = GeneratedArtifact("wrapkit_stitched.png", "image/png", outFile, outFile.length()),
                    widthPx = w,
                    heightPx = h,
                    originalBytes = multi.files.sumOf { it.byteSize },
                    metadataEntries = listOf("Images" to "${decoded.size}", "Layout" to layout),
                ),
            )
        } finally {
            decoded.forEach { it.recycle() }
        }
    }

    private fun stitchVertical(imgs: List<Bitmap>, gap: Int): Bitmap {
        val targetW = imgs.minOf { it.width }.coerceIn(480, 1440)
        val scaled = imgs.map { b -> Bitmap.createScaledBitmap(b, targetW, (b.height * targetW.toFloat() / b.width).roundToInt().coerceAtLeast(1), true) }
        val totalH = scaled.sumOf { it.height } + gap * (scaled.size - 1)
        val canvasBmp = Bitmap.createBitmap(targetW, totalH.coerceAtMost(12_000), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        canvas.drawColor(Color.parseColor("#F5F2EB"))
        var y = 0f
        scaled.forEach { b ->
            canvas.drawBitmap(b, 0f, y, null)
            y += b.height + gap
            b.recycle()
        }
        return canvasBmp
    }

    private fun stitchHorizontal(imgs: List<Bitmap>, gap: Int): Bitmap {
        val targetH = imgs.minOf { it.height }.coerceIn(480, 1440)
        val scaled = imgs.map { b -> Bitmap.createScaledBitmap(b, (b.width * targetH.toFloat() / b.height).roundToInt().coerceAtLeast(1), targetH, true) }
        val totalW = scaled.sumOf { it.width } + gap * (scaled.size - 1)
        val canvasBmp = Bitmap.createBitmap(totalW.coerceAtMost(12_000), targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        canvas.drawColor(Color.parseColor("#F5F2EB"))
        var x = 0f
        scaled.forEach { b ->
            canvas.drawBitmap(b, x, 0f, null)
            x += b.width + gap
            b.recycle()
        }
        return canvasBmp
    }

    private fun stitchGrid(imgs: List<Bitmap>, gap: Int): Bitmap {
        val cell = 640
        val cols = 2
        val rows = if (imgs.size > 2) 2 else 1
        val out = Bitmap.createBitmap(cols * cell + gap * 3, rows * cell + gap * (rows + 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#F5F2EB"))
        imgs.forEachIndexed { idx, b ->
            val r = idx / 2
            val c = idx % 2
            val left = gap + c * (cell + gap)
            val top = gap + r * (cell + gap)
            val srcSize = min(b.width, b.height)
            val sx = (b.width - srcSize) / 2
            val sy = (b.height - srcSize) / 2
            canvas.drawBitmap(b, Rect(sx, sy, sx + srcSize, sy + srcSize), RectF(left.toFloat(), top.toFloat(), (left + cell).toFloat(), (top + cell).toFloat()), null)
        }
        return out
    }
}

/** Simulates Protanopia, Deuteranopia, Tritanopia, and Achromatopsia color-vision deficiency on UI/photos. */
class ColorblindImageSimEngine : ToolEngine<ToolInput, ToolOutput.ImagePreviewResult> {
    override val definition = ToolDefinition(
        id = "colorblind-image-sim",
        title = "Colorblindness Vision Sim",
        subtitle = "Simulate Protanopia, Deuteranopia, Tritanopia, or Achromatopsia on UI screenshots",
        primaryCategory = ToolCategory.DESIGN,
        categories = persistentSetOf(ToolCategory.DESIGN, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Color Systems",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("colorblind", "accessibility", "deuteranopia", "protanopia", "tritanopia", "wcag"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "vision",
                label = "Simulation Type",
                defaultKey = "deuteranopia",
                choices = listOf(
                    ChoiceItem("deuteranopia", "Deuteranopia (Red-Green, most common)"),
                    ChoiceItem("protanopia", "Protanopia (Red-blind)"),
                    ChoiceItem("tritanopia", "Tritanopia (Blue-Yellow)"),
                    ChoiceItem("achromatopsia", "Achromatopsia (Monochrome)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select an image to inspect.")
        if (single.file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Select a valid image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.ImagePreviewResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing image.", "MISSING_IMAGE")
        val vision = single.options["vision"] ?: "deuteranopia"
        val tempIn = context.workspace.allocateTempFile("cvd_src", ".img")
        single.file.copyToFile(tempIn)
        val (src, _) = SafeBitmapDecoder.decodeBounded(tempIn, 12_000_000L)

        val matrixArr = when (vision) {
            "protanopia" -> floatArrayOf(
                0.567f, 0.433f, 0f, 0f, 0f,
                0.558f, 0.442f, 0f, 0f, 0f,
                0f, 0.242f, 0.758f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
            "tritanopia" -> floatArrayOf(
                0.95f, 0.05f, 0f, 0f, 0f,
                0f, 0.433f, 0.567f, 0f, 0f,
                0f, 0.475f, 0.525f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
            "achromatopsia" -> floatArrayOf(
                0.299f, 0.587f, 0.114f, 0f, 0f,
                0.299f, 0.587f, 0.114f, 0f, 0f,
                0.299f, 0.587f, 0.114f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
            else -> floatArrayOf(
                0.625f, 0.375f, 0f, 0f, 0f,
                0.700f, 0.300f, 0f, 0f, 0f,
                0f, 0.300f, 0.700f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        }
        val outBmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixArr)) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        src.recycle()

        val outFile = context.workspace.allocateTempFile("cvd_$vision", ".png")
        FileOutputStream(outFile).use { outBmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        val w = outBmp.width
        val h = outBmp.height
        outBmp.recycle()

        return ToolResult.Success(
            ToolOutput.ImagePreviewResult(
                artifact = GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_$vision.png", "image/png", outFile, outFile.length()),
                widthPx = w,
                heightPx = h,
                originalBytes = single.file.byteSize,
                metadataEntries = listOf("Profile" to vision.uppercase()),
            ),
        )
    }
}

/** Converts an image into crisp copyable monospace ASCII character art offline. */
class ImageAsciiArtEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "image-ascii-art",
        title = "Image to ASCII Art",
        subtitle = "Downsample any photo or icon into monospace character art",
        primaryCategory = ToolCategory.IMAGES,
        categories = persistentSetOf(ToolCategory.IMAGES, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Convert & Icons",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("ascii", "art", "monochrome", "text", "terminal"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("width_cols", "Width (Characters)", 24, 120, defaultValue = 64),
            ToolOptionSpec.Toggle("invert", "Invert dark/light ramp", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select an image to convert.")
        if (single.file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Select a valid image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing image.", "MISSING_IMG")
        val cols = (single.options["width_cols"]?.toIntOrNull() ?: 64).coerceIn(16, 140)
        val invert = single.options["invert"]?.toBooleanStrictOrNull() ?: false
        val tempIn = context.workspace.allocateTempFile("ascii_src", ".img")
        single.file.copyToFile(tempIn)
        val (src, _) = SafeBitmapDecoder.decodeBounded(tempIn, 8_000_000L)
        val rows = max(8, ((src.height.toFloat() / src.width) * cols * 0.5f).roundToInt())
        val scaled = Bitmap.createScaledBitmap(src, cols, rows, true)
        src.recycle()

        val ramp = if (invert) " .:-=+*#%@" else "@%#*+=-:. "
        val sb = StringBuilder(rows * (cols + 1))
        for (y in 0 until rows) {
            context.checkCancelled()
            for (x in 0 until cols) {
                val px = scaled.getPixel(x, y)
                val lum = (0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)) / 255.0
                val idx = (lum * (ramp.length - 1)).roundToInt().coerceIn(0, ramp.length - 1)
                sb.append(ramp[idx])
            }
            if (y + 1 < rows) sb.append('\n')
        }
        scaled.recycle()

        return ToolResult.Success(
            ToolOutput.TextResult(
                primaryText = sb.toString(),
                formatLabel = "ASCII ART",
                metrics = listOf(MetricItem("Grid", "${cols}×$rows")),
            ),
        )
    }
}

/** Lossless 1-bit-per-channel PNG LSB Steganography helper to hide or extract short UTF-8 messages locally. */
class PngSteganographyEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "png-steganography",
        title = "PNG Steganography (LSB)",
        subtitle = "Embed or extract hidden UTF-8 text inside lossless PNG pixel LSBs (FLAG_SECURE)",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.IMAGE,
        archetype = WorkspaceArchetype.VISUAL_CANVAS,
        subGroup = "Data Hiding",
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("steganography", "lsb", "png", "hide", "secret", "watermark"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Mode",
                defaultKey = "hide",
                choices = listOf(
                    ChoiceItem("hide", "Hide Message inside PNG"),
                    ChoiceItem("extract", "Extract Hidden Message to .txt"),
                ),
            ),
            ToolOptionSpec.TextField("secret_text", "Hidden Message", defaultValue = "", placeholder = "Secret message to hide", isSensitive = true),
        ),
        safetyNote = "PNG compression must remain lossless when transmitting stego PNGs; JPEG re-encoding destroys LSB bits.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a PNG or image.")
        if (single.file.detectedType != WrapKitFileType.IMAGE) return ValidationResult.Invalid("Select a valid image.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing image.", "MISSING_IMG")
        val mode = single.options["mode"] ?: "hide"
        val tempIn = context.workspace.allocateTempFile("steg_in", ".img")
        single.file.copyToFile(tempIn)
        val (src, _) = SafeBitmapDecoder.decodeBounded(tempIn, 8_000_000L)

        if (mode == "extract") {
            return extractPayload(src, context)
        }
        val secret = single.options["secret_text"].orEmpty()
        if (secret.isEmpty()) {
            src.recycle()
            return ToolResult.Failure("Open Studio Options and enter a secret message to embed.", "STEG_EMPTY_MSG")
        }
        val msgBytes = secret.encodeToByteArray()
        val packet = ByteBuffer.allocate(8 + msgBytes.size).apply {
            put(MAGIC)
            putInt(msgBytes.size)
            put(msgBytes)
        }.array()
        val bitsNeeded = packet.size * 8
        val capacityBits = src.width.toLong() * src.height.toLong() * 3L
        if (bitsNeeded > capacityBits) {
            src.recycle()
            return ToolResult.Failure("Image is too small (${capacityBits / 8} bytes capacity) for ${packet.size}-byte payload.", "STEG_CAPACITY")
        }

        val mutable = src.copy(Bitmap.Config.ARGB_8888, true)
        src.recycle()
        val pixels = IntArray(mutable.width * mutable.height)
        mutable.getPixels(pixels, 0, mutable.width, 0, 0, mutable.width, mutable.height)

        var bitIdx = 0
        for (pIdx in pixels.indices) {
            if (bitIdx >= bitsNeeded) break
            var r = Color.red(pixels[pIdx])
            var g = Color.green(pixels[pIdx])
            var b = Color.blue(pixels[pIdx])
            val a = Color.alpha(pixels[pIdx])
            if (bitIdx < bitsNeeded) r = (r and 0xFE) or getBit(packet, bitIdx++)
            if (bitIdx < bitsNeeded) g = (g and 0xFE) or getBit(packet, bitIdx++)
            if (bitIdx < bitsNeeded) b = (b and 0xFE) or getBit(packet, bitIdx++)
            pixels[pIdx] = Color.argb(a, r, g, b)
        }
        mutable.setPixels(pixels, 0, mutable.width, 0, 0, mutable.width, mutable.height)
        val outFile = context.workspace.allocateTempFile("stego_encoded", ".png")
        FileOutputStream(outFile).use { mutable.compress(Bitmap.CompressFormat.PNG, 100, it) }
        mutable.recycle()

        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_steg.png", "image/png", outFile, outFile.length())),
                headline = "Embedded ${msgBytes.size} encrypted/hidden UTF-8 bytes into lossless PNG",
                details = listOf(MetricItem("Payload", "${msgBytes.size} B"), MetricItem("Output", formatBytes(outFile.length()))),
            ),
        )
    }

    private fun extractPayload(src: Bitmap, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val pixels = IntArray(src.width * src.height)
        src.getPixels(pixels, 0, src.width, 0, 0, src.width, src.height)
        src.recycle()

        val headerBytes = readBytes(pixels, 0, 8)
        if (!headerBytes.copyOfRange(0, 4).contentEquals(MAGIC)) {
            return ToolResult.Failure("No WrapKit LSB steganography payload detected in this image.", "STEG_NO_HEADER")
        }
        val len = ByteBuffer.wrap(headerBytes, 4, 4).int
        if (len <= 0 || len > 500_000 || (8 + len) * 8L > pixels.size * 3L) {
            return ToolResult.Failure("Corrupted steganography payload header.", "STEG_BAD_LEN")
        }
        val full = readBytes(pixels, 0, 8 + len)
        val decodedText = full.copyOfRange(8, 8 + len).decodeToString()
        val outFile = context.workspace.allocateTempFile("extracted_secret", ".txt")
        outFile.writeText(decodedText)
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("extracted_message.txt", "text/plain", outFile, outFile.length())),
                headline = "Extracted hidden message ($len bytes): \"${decodedText.take(120)}\"",
                details = listOf(MetricItem("Decoded", "$len bytes")),
            ),
        )
    }

    private fun getBit(arr: ByteArray, bitPos: Int): Int =
        ((arr[bitPos ushr 3].toInt() ushr (7 - (bitPos and 7))) and 1)

    private fun readBytes(pixels: IntArray, startByte: Int, count: Int): ByteArray {
        val out = ByteArray(count)
        for (bIdx in 0 until count) {
            var byteVal = 0
            for (bit in 0..7) {
                val absBit = (startByte + bIdx) * 8 + bit
                val pxIdx = absBit / 3
                val chan = absBit % 3
                val px = pixels[pxIdx]
                val lsb = when (chan) {
                    0 -> Color.red(px) and 1
                    1 -> Color.green(px) and 1
                    else -> Color.blue(px) and 1
                }
                byteVal = (byteVal shl 1) or lsb
            }
            out[bIdx] = byteVal.toByte()
        }
        return out
    }

    private companion object {
        val MAGIC = byteArrayOf('W'.code.toByte(), 'K'.code.toByte(), 'S'.code.toByte(), 'T'.code.toByte())
    }
}
