package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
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
import java.io.ByteArrayOutputStream
import java.io.File

internal object PdfBoxInitializer {
    @Volatile
    private var initialized = false

    fun ensureInit(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }
}

class MergePdfEngine(
    private val context: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "merge-pdf",
        title = "Merge PDF",
        subtitle = "Combine multiple PDF documents in order locally",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isFeatured = true,
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("split-pdf", "images-to-pdf"),
        keywords = persistentListOf("merge", "combine", "join", "pdf"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val files = (input as? ToolInput.MultiFile)?.files
            ?: return ValidationResult.Invalid("Select 2 or more PDF files to merge.")
        if (files.size < 2) return ValidationResult.Invalid("Select at least 2 PDF files.")
        val totalSize = files.sumOf { it.byteSize }
        if (totalSize > policy.maxTotalInputBytes) {
            return ValidationResult.Invalid("Combined PDFs exceed ${policy.maxTotalInputBytes / (1024 * 1024)} MB policy.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        executionContext: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val multi = input as? ToolInput.MultiFile
            ?: return ToolResult.Failure("Select PDF files to merge.", "MISSING_PDFS")
        PdfBoxInitializer.ensureInit(context)

        val merger = PDFMergerUtility()
        val outFile = executionContext.workspace.allocateTempFile("merged", ".pdf")
        merger.destinationFileName = outFile.absolutePath

        multi.files.forEachIndexed { idx, src ->
            executionContext.checkCancelled()
            executionContext.progress.report((idx + 1).toFloat() / (multi.files.size + 1), "Staging ${src.displayName}")
            val tempIn = executionContext.workspace.allocateTempFile("pdf_part_$idx", ".pdf")
            src.copyToFile(tempIn)
            merger.addSource(tempIn)
        }

        executionContext.progress.report(0.85f, "Merging PDF streams…")
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())

        val pageCount = PDDocument.load(outFile, MemoryUsageSetting.setupTempFileOnly()).use { it.numberOfPages }
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(
                    GeneratedArtifact(
                        suggestedFileName = "wrapkit_merged.pdf",
                        mimeType = "application/pdf",
                        file = outFile,
                        byteSize = outFile.length(),
                    ),
                ),
                headline = "Merged ${multi.files.size} PDFs ($pageCount pages)",
                details = listOf(
                    MetricItem("Inputs", multi.files.size.toString()),
                    MetricItem("Total Pages", pageCount.toString()),
                    MetricItem("Output Size", formatBytes(outFile.length())),
                ),
            ),
        )
    }
}

class SplitPdfEngine(
    private val context: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "split-pdf",
        title = "Split & Extract PDF",
        subtitle = "Extract selected pages or ranges (e.g. 1-3, 5) into a new PDF",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("merge-pdf", "images-to-pdf"),
        keywords = persistentListOf("split", "extract", "pages", "range", "pdf"),
        options = persistentListOf(
            ToolOptionSpec.TextField(
                key = "ranges",
                label = "Page Ranges (1-based)",
                defaultValue = "1",
                placeholder = "e.g. 1-3, 5, 8",
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (file.detectedType != WrapKitFileType.PDF) {
            return ValidationResult.Invalid("Selected file is not a PDF.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        executionContext: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select a PDF file.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(context)

        val srcTemp = executionContext.workspace.allocateTempFile("split_src", ".pdf")
        single.file.copyToFile(srcTemp)
        executionContext.checkCancelled()

        val rangeSpec = single.options["ranges"]?.trim().orEmpty().ifEmpty { "1" }
        val outFile = executionContext.workspace.allocateTempFile("extracted", ".pdf")
        var totalPages = 0
        var extractedCount = 0

        PDDocument.load(srcTemp, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
            totalPages = srcDoc.numberOfPages
            val pagesToKeep = parsePageRanges(rangeSpec, totalPages)
            if (pagesToKeep.isEmpty()) {
                return ToolResult.Failure(
                    "No valid pages matched '$rangeSpec' (document has $totalPages pages).",
                    "INVALID_PAGE_RANGE",
                )
            }
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                pagesToKeep.forEachIndexed { idx, oneBasedPage ->
                    executionContext.checkCancelled()
                    executionContext.progress.report((idx + 1).toFloat() / pagesToKeep.size, "Extracting page $oneBasedPage")
                    outDoc.importPage(srcDoc.getPage(oneBasedPage - 1))
                }
                extractedCount = outDoc.numberOfPages
                outDoc.save(outFile)
            }
        }

        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(
                    GeneratedArtifact(
                        suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_extracted.pdf",
                        mimeType = "application/pdf",
                        file = outFile,
                        byteSize = outFile.length(),
                    ),
                ),
                headline = "Extracted $extractedCount of $totalPages pages",
                details = listOf(
                    MetricItem("Extracted", "$extractedCount pages"),
                    MetricItem("Source Pages", totalPages.toString()),
                    MetricItem("Output Size", formatBytes(outFile.length())),
                ),
            ),
        )
    }

    private fun parsePageRanges(spec: String, maxPages: Int): List<Int> {
        val result = mutableListOf<Int>()
        for (part in spec.split(',')) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            if ('-' in trimmed) {
                val bounds = trimmed.split('-', limit = 2)
                val start = bounds[0].trim().toIntOrNull() ?: continue
                val end = bounds[1].trim().toIntOrNull() ?: continue
                if (start in 1..maxPages && end in 1..maxPages && start <= end) {
                    for (p in start..end) {
                        if (p !in result) result += p
                    }
                }
            } else {
                val p = trimmed.toIntOrNull() ?: continue
                if (p in 1..maxPages && p !in result) result += p
            }
        }
        return result
    }
}

class ImagesToPdfEngine(
    private val context: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "images-to-pdf",
        title = "Images to PDF",
        subtitle = "Combine one or more photos into a crisp A4 or fit-to-image PDF",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.IMAGE),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isFeatured = true,
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("merge-pdf", "image-compressor"),
        keywords = persistentListOf("images to pdf", "scan", "photos", "pdf", "combine"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "pageSize",
                label = "Page Size",
                defaultKey = "a4",
                choices = listOf(
                    ChoiceItem("a4", "A4 (Fit with margin)"),
                    ChoiceItem("fit", "Exact Image Size"),
                ),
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
        executionContext: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val files = when (input) {
            is ToolInput.MultiFile -> input.files
            is ToolInput.SingleFile -> listOf(input.file)
            else -> return ToolResult.Failure("No images selected.", "MISSING_IMAGES")
        }
        val opts = when (input) {
            is ToolInput.MultiFile -> input.options
            is ToolInput.SingleFile -> input.options
            else -> emptyMap()
        }
        val pageMode = opts["pageSize"] ?: "a4"
        PdfBoxInitializer.ensureInit(context)

        val outFile = executionContext.workspace.allocateTempFile("images_bundle", ".pdf")
        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            files.forEachIndexed { idx, imgSource ->
                executionContext.checkCancelled()
                executionContext.progress.report((idx + 1).toFloat() / files.size, "Adding ${imgSource.displayName}")
                val tempImg = executionContext.workspace.allocateTempFile("pdf_img_$idx", ".bin")
                imgSource.copyToFile(tempImg)
                val (bitmap, _) = SafeBitmapDecoder.decodeBounded(tempImg, 12_000_000L)

                val pdImage = if (bitmap.hasAlpha()) {
                    LosslessFactory.createFromImage(doc, bitmap)
                } else {
                    val jpegStream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, jpegStream)
                    JPEGFactory.createFromByteArray(doc, jpegStream.toByteArray())
                }

                val rect = if (pageMode == "fit") {
                    PDRectangle(bitmap.width.toFloat(), bitmap.height.toFloat())
                } else {
                    PDRectangle.A4
                }
                val page = PDPage(rect)
                doc.addPage(page)

                val margin = if (pageMode == "fit") 0f else 24f
                val availW = rect.width - margin * 2f
                val availH = rect.height - margin * 2f
                val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
                val drawW = bitmap.width * scale
                val drawH = bitmap.height * scale
                val drawX = (rect.width - drawW) / 2f
                val drawY = (rect.height - drawH) / 2f

                PDPageContentStream(doc, page).use { stream ->
                    stream.drawImage(pdImage, drawX, drawY, drawW, drawH)
                }
                bitmap.recycle()
            }
            doc.save(outFile)
        }

        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(
                    GeneratedArtifact(
                        suggestedFileName = "wrapkit_images.pdf",
                        mimeType = "application/pdf",
                        file = outFile,
                        byteSize = outFile.length(),
                    ),
                ),
                headline = "Created ${files.size}-page PDF (${formatBytes(outFile.length())})",
                details = listOf(
                    MetricItem("Pages", files.size.toString()),
                    MetricItem("Output Size", formatBytes(outFile.length())),
                ),
            ),
        )
    }
}
