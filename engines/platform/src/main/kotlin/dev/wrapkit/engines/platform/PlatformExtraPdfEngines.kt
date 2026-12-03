package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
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
import kotlin.math.roundToInt

/**
 * Extracts readable text layer and document info metadata from local PDFs.
 */
class PdfTextAndMetadataEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "pdf-text-extractor",
        title = "PDF Text & Metadata",
        subtitle = "Extract searchable text layers and inspect PDF info dictionary offline",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.TEXT, ToolCategory.FILES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("pdf-strip-metadata", "split-pdf", "pdf-redact"),
        keywords = persistentListOf("pdf", "text", "extract", "metadata", "reader", "info"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Selected file is not a PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No PDF selected.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val tempPdf = context.workspace.allocateTempFile("txt_src", ".pdf")
        single.file.copyToFile(tempPdf)
        context.checkCancelled()

        return try {
            PDDocument.load(tempPdf, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val stripper = PDFTextStripper().apply {
                    startPage = 1
                    endPage = minOf(doc.numberOfPages, context.policy.maxPdfPages)
                }
                val text = stripper.getText(doc).trim()
                val info = doc.documentInformation
                val xmpPresent = doc.documentCatalog.metadata != null
                val metaHeader = buildString {
                    appendLine("--- METADATA ---")
                    appendLine("Pages: ${doc.numberOfPages}")
                    appendLine("Encrypted: ${doc.isEncrypted}")
                    appendLine("XMP Metadata Stream: ${if (xmpPresent) "Present" else "Absent"}")
                    info.title?.let { appendLine("Title: $it") }
                    info.author?.let { appendLine("Author: $it") }
                    info.creator?.let { appendLine("Creator: $it") }
                    info.producer?.let { appendLine("Producer: $it") }
                    appendLine("\n--- EXTRACTED TEXT ---")
                    append(if (text.isBlank()) "(No selectable text layer found — document may be rasterized)" else text)
                }
                ToolResult.Success(
                    ToolOutput.TextResult(
                        primaryText = metaHeader,
                        formatLabel = "PDF TEXT",
                        metrics = listOf(
                            MetricItem("Pages", "${doc.numberOfPages}"),
                            MetricItem("Chars", "${text.length}"),
                            MetricItem("XMP", if (xmpPresent) "Present" else "Clean"),
                        ),
                    ),
                )
            }
        } catch (e: Exception) {
            ToolResult.Failure("Unable to inspect PDF: ${e.message}", "PDF_READ_ERROR")
        }
    }
}

/**
 * Rotates all pages, reverses page order, or removes pages cleanly inside a new PDF.
 */
class PdfPageOrganizerEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-organizer",
        title = "PDF Page Organizer",
        subtitle = "Rotate pages, reverse order, or delete unwanted pages locally",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("split-pdf", "merge-pdf"),
        keywords = persistentListOf("rotate", "reverse", "delete", "pages", "organize", "pdf"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "rotate",
                label = "Rotate All Pages",
                defaultKey = "0",
                choices = listOf(ChoiceItem("0", "No Rotation"), ChoiceItem("90", "90° CW"), ChoiceItem("180", "180°"), ChoiceItem("270", "270°")),
            ),
            ToolOptionSpec.Toggle("reverse", "Reverse page order", false),
            ToolOptionSpec.TextField("delete_pages", "Delete Pages (1-based)", defaultValue = "", placeholder = "e.g. 2, 4"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Selected file is not a PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select a PDF.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val rot = single.options["rotate"]?.toIntOrNull() ?: 0
        val reverse = single.options["reverse"]?.toBooleanStrictOrNull() ?: false
        val deletes = single.options["delete_pages"].orEmpty()
            .split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()

        val tempPdf = context.workspace.allocateTempFile("org_src", ".pdf")
        single.file.copyToFile(tempPdf)
        val outFile = context.workspace.allocateTempFile("organized", ".pdf")

        return try {
            var keptCount = 0
            PDDocument.load(tempPdf, MemoryUsageSetting.setupTempFileOnly()).use { src ->
                val indices = (1..src.numberOfPages).filter { it !in deletes }
                    .let { if (reverse) it.reversed() else it }
                if (indices.isEmpty()) {
                    return ToolResult.Failure("Cannot delete all pages from document.", "EMPTY_PDF")
                }
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { dst ->
                    indices.forEach { oneBased ->
                        context.checkCancelled()
                        val imported = dst.importPage(src.getPage(oneBased - 1))
                        if (rot != 0) imported.rotation = (imported.rotation + rot) % 360
                    }
                    keptCount = dst.numberOfPages
                    dst.save(outFile)
                }
            }
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_organized.pdf",
                            mimeType = "application/pdf",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Saved organized PDF ($keptCount pages)",
                    details = listOf(MetricItem("Pages", "$keptCount"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (e: Exception) {
            ToolResult.Failure("Failed to organize PDF: ${e.message}", "PDF_ORGANIZE_ERROR")
        }
    }
}

/**
 * Stamps diagonal vector text watermarks across every page of a local PDF.
 */
class PdfWatermarkEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-watermark",
        title = "PDF Watermark Stamp",
        subtitle = "Apply diagonal translucent vector watermark text to every PDF page",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.BUSINESS, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("pdf-protect", "pdf-redact"),
        keywords = persistentListOf("watermark", "stamp", "confidential", "draft", "pdf"),
        options = persistentListOf(
            ToolOptionSpec.TextField("stamp", "Watermark Text", defaultValue = "CONFIDENTIAL", placeholder = "DRAFT / CONFIDENTIAL"),
            ToolOptionSpec.IntSlider("opacity", "Opacity", min = 10, max = 60, step = 5, defaultValue = 25, unit = "%"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Selected file is not a PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No PDF provided.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val stamp = single.options["stamp"].orEmpty().trim().ifEmpty { "CONFIDENTIAL" }.take(40)
        val alpha = ((single.options["opacity"]?.toIntOrNull() ?: 25).coerceIn(10, 60)) / 100f

        val tempPdf = context.workspace.allocateTempFile("wm_src", ".pdf")
        single.file.copyToFile(tempPdf)
        val outFile = context.workspace.allocateTempFile("watermarked", ".pdf")

        return try {
            var pages = 0
            PDDocument.load(tempPdf, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                pages = doc.numberOfPages
                val font = PDType1Font.HELVETICA_BOLD
                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha }

                for (i in 0 until pages) {
                    context.checkCancelled()
                    val page = doc.getPage(i)
                    val box = page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.setGraphicsStateParameters(gs)
                        cs.setNonStrokingColor(0.35f, 0.38f, 0.42f)
                        cs.beginText()
                        cs.setFont(font, 46f)
                        val textMatrix = Matrix.getRotateInstance(Math.toRadians(35.0), box.width * 0.20f, box.height * 0.35f)
                        cs.setTextMatrix(textMatrix)
                        cs.showText(stamp)
                        cs.endText()
                    }
                }
                doc.save(outFile)
            }
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_watermarked.pdf",
                            mimeType = "application/pdf",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Stamped '$stamp' across $pages pages",
                    details = listOf(MetricItem("Pages", "$pages"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (e: Exception) {
            ToolResult.Failure("Watermark failed: ${e.message}", "PDF_WATERMARK_ERROR")
        }
    }
}

/**
 * Compresses PDFs by re-rendering pages cleanly at controlled DPI + JPEG quality locally.
 */
class PdfCompressorEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-compressor",
        title = "PDF Size Compressor",
        subtitle = "Shrink heavy scanned or image-rich PDFs via bounded DPI & JPEG compression",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("split-pdf", "pdf-strip-metadata", "pdf-redact"),
        keywords = persistentListOf("compress", "shrink", "reduce", "size", "pdf"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "preset",
                label = "Compression Preset",
                defaultKey = "balanced",
                choices = listOf(
                    ChoiceItem("compact", "Small (110 DPI, 65%)"),
                    ChoiceItem("balanced", "Balanced (144 DPI, 78%)"),
                    ChoiceItem("high", "Crisp (192 DPI, 86%)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Selected file is not a PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No PDF provided.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)

        val (dpiScale, jpgQual) = when (single.options["preset"] ?: "balanced") {
            "compact" -> 1.5f to 65
            "high" -> 2.6f to 86
            else -> 2.0f to 78
        }

        val tempPdf = context.workspace.allocateTempFile("comp_src", ".pdf")
        single.file.copyToFile(tempPdf)
        val origSize = tempPdf.length()
        val outFile = context.workspace.allocateTempFile("compressed", ".pdf")

        return try {
            val pfd = ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY)
            var count = 0
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    count = renderer.pageCount
                    if (count > context.policy.maxPdfPages) {
                        return ToolResult.Failure("PDF exceeds ${context.policy.maxPdfPages} page policy.", "PAGE_CAP")
                    }
                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                        for (i in 0 until count) {
                            context.checkCancelled()
                            context.progress.report((i + 1).toFloat() / count, "Compressing page ${i + 1}/$count")
                            renderer.openPage(i).use { page ->
                                val ptW = page.width.toFloat()
                                val ptH = page.height.toFloat()
                                val bmpW = (ptW * dpiScale).roundToInt().coerceIn(200, 2400)
                                val bmpH = (ptH * dpiScale).roundToInt().coerceIn(200, 3200)
                                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val jpgBytes = ByteArrayOutputStream().apply {
                                    bmp.compress(Bitmap.CompressFormat.JPEG, jpgQual, this)
                                }.toByteArray()
                                bmp.recycle()

                                val pdImg = JPEGFactory.createFromByteArray(outDoc, jpgBytes)
                                val pdPage = com.tom_roush.pdfbox.pdmodel.PDPage(
                                    com.tom_roush.pdfbox.pdmodel.common.PDRectangle(ptW, ptH),
                                )
                                outDoc.addPage(pdPage)
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImg, 0f, 0f, ptW, ptH)
                                }
                            }
                        }
                        outDoc.save(outFile)
                    }
                }
            }

            val savedPct = if (origSize > 0) ((1.0 - outFile.length().toDouble() / origSize) * 100.0) else 0.0
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_compressed.pdf",
                            mimeType = "application/pdf",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Compressed $count pages (${formatBytes(origSize)} -> ${formatBytes(outFile.length())})",
                    details = listOf(
                        MetricItem("Before", formatBytes(origSize)),
                        MetricItem("After", formatBytes(outFile.length())),
                        MetricItem("Delta", "${"%.1f".format(savedPct)}%"),
                    ),
                ),
            )
        } catch (e: Exception) {
            ToolResult.Failure("PDF compression failed: ${e.message}", "PDF_COMPRESS_ERROR")
        }
    }
}

/**
 * Encrypts PDFs with AES-256 or unlocks password-protected PDFs locally.
 */
class PdfProtectEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-protect",
        title = "PDF Password Protect",
        subtitle = "Encrypt a PDF with AES-256 password lock or remove known protection",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("pdf-redact", "pdf-strip-metadata"),
        keywords = persistentListOf("encrypt", "password", "lock", "unlock", "aes256", "pdf"),
        safetyNote = "Applies AES-256 PDF Standard Security Handler offline. Passwords are never saved to history.",
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Action",
                defaultKey = "encrypt",
                choices = listOf(ChoiceItem("encrypt", "Lock with AES-256"), ChoiceItem("unlock", "Unlock PDF")),
            ),
            ToolOptionSpec.TextField("password", "PDF Password", defaultValue = "", placeholder = "Enter passphrase", isSensitive = true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (single.file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Selected file is not a PDF.")
        if (single.options["password"].orEmpty().isEmpty()) {
            return ValidationResult.Invalid("Set a password under Options → PDF Password first.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select a PDF file.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val mode = single.options["mode"] ?: "encrypt"
        val pass = single.options["password"].orEmpty()

        val tempPdf = context.workspace.allocateTempFile("prot_src", ".pdf")
        single.file.copyToFile(tempPdf)
        val outFile = context.workspace.allocateTempFile("protected", ".pdf")

        return try {
            if (mode == "unlock") {
                PDDocument.load(tempPdf, pass, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(outFile)
                }
            } else {
                PDDocument.load(tempPdf, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    val ap = AccessPermission()
                    val spp = StandardProtectionPolicy(pass, pass, ap).apply {
                        encryptionKeyLength = 256
                        permissions = ap
                    }
                    doc.protect(spp)
                    doc.save(outFile)
                }
            }
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_${if (mode == "unlock") "unlocked" else "locked"}.pdf",
                            mimeType = "application/pdf",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = if (mode == "unlock") "Unlocked PDF successfully" else "Encrypted PDF with AES-256",
                    details = listOf(MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (e: Exception) {
            ToolResult.Failure(
                if (mode == "unlock") "Wrong password or unsupported encryption: ${e.message}" else "Encryption failed: ${e.message}",
                "PDF_PROTECT_ERROR",
            )
        }
    }
}

/**
 * Removes DocumentInformation and XMP metadata packets from PDFs cleanly.
 */
class PdfMetadataStripEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-strip-metadata",
        title = "Remove PDF Metadata",
        subtitle = "Scrub Author, Software, Creator, and XMP metadata packets locally",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("pdf-text-extractor", "pdf-redact"),
        keywords = persistentListOf("strip", "remove", "metadata", "xmp", "author", "privacy", "pdf"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a PDF file.")
        if (file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Selected file is not a PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No PDF provided.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val tempPdf = context.workspace.allocateTempFile("strip_src", ".pdf")
        single.file.copyToFile(tempPdf)
        val outFile = context.workspace.allocateTempFile("stripped", ".pdf")

        return try {
            PDDocument.load(tempPdf, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                doc.documentInformation = PDDocumentInformation()
                doc.documentCatalog.metadata = null
                doc.save(outFile)
            }
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_clean_meta.pdf",
                            mimeType = "application/pdf",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Removed Info & XMP metadata cleanly",
                    details = listOf(MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (e: Exception) {
            ToolResult.Failure("Metadata scrub failed: ${e.message}", "PDF_META_ERROR")
        }
    }
}
