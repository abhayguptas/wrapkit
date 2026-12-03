package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.re2j.Pattern
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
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
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Normalized [0f..1f] rectangle in display-top-left page coordinates.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * Extracts exact character-span bounding boxes across PDF pages matching RE2/J patterns or literal terms.
 */
object PdfRedactionTargetFinder {
    private val EMAIL_RE2: Pattern = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val PHONE_RE2: Pattern = Pattern.compile("(?:\\+?\\d{1,3}[\\s.-]?)?(?:\\(\\d{2,4}\\)|\\d{2,4})[\\s.-]?\\d{3,4}[\\s.-]?\\d{3,4}")
    private val SECRET_ID_RE2: Pattern = Pattern.compile(
        "\\b\\d{3}[-\\s]?\\d{2}[-\\s]?\\d{4}\\b|\\b\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b|\\b[A-Z]{5}\\d{4}[A-Z]\\b|(?:\\d[ -]*?){13,19}",
    )

    fun findNormalizedBoxes(
        doc: PDDocument,
        customTerms: List<String>,
        redactEmails: Boolean,
        redactPhones: Boolean,
        redactIds: Boolean,
        ignoreCase: Boolean = true,
    ): Map<Int, List<NormalizedRect>> {
        val boxesByPage = mutableMapOf<Int, MutableList<NormalizedRect>>()
        val compiledTerms = customTerms
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(50)
            .map { Pattern.compile(Pattern.quote(it), if (ignoreCase) Pattern.CASE_INSENSITIVE else 0) }

        val activePatterns = buildList {
            addAll(compiledTerms)
            if (redactEmails) add(EMAIL_RE2)
            if (redactPhones) add(PHONE_RE2)
            if (redactIds) add(SECRET_ID_RE2)
        }
        if (activePatterns.isEmpty()) return emptyMap()

        for (pageZeroIdx in 0 until doc.numberOfPages) {
            val found = mutableListOf<NormalizedRect>()
            val stripper = object : PDFTextStripper() {
                override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                    if (text.isEmpty() || textPositions.isEmpty()) return
                    for (pat in activePatterns) {
                        val m = pat.matcher(text)
                        while (m.find()) {
                            val startIdx = m.start().coerceIn(0, textPositions.lastIndex)
                            val endIdx = (m.end() - 1).coerceIn(startIdx, textPositions.lastIndex)
                            val slice = textPositions.subList(startIdx, endIdx + 1)
                            val minX = slice.minOf { it.xDirAdj }
                            val maxX = slice.maxOf { it.xDirAdj + it.widthDirAdj }
                            val maxBaseY = slice.maxOf { it.yDirAdj }
                            val maxH = slice.maxOf { it.heightDir.coerceAtLeast(it.fontSizeInPt * 0.9f) }
                            val pageW = slice.first().pageWidth.coerceAtLeast(1f)
                            val pageH = slice.first().pageHeight.coerceAtLeast(1f)

                            val padX = 2.5f
                            val topY = (maxBaseY - maxH * 1.18f).coerceAtLeast(0f)
                            val bottomY = (maxBaseY + maxH * 0.35f).coerceAtMost(pageH)
                            found += NormalizedRect(
                                left = ((minX - padX) / pageW).coerceIn(0f, 1f),
                                top = (topY / pageH).coerceIn(0f, 1f),
                                right = ((maxX + padX) / pageW).coerceIn(0f, 1f),
                                bottom = (bottomY / pageH).coerceIn(0f, 1f),
                            )
                        }
                    }
                }
            }.apply {
                startPage = pageZeroIdx + 1
                endPage = pageZeroIdx + 1
            }
            stripper.getText(doc)
            if (found.isNotEmpty()) {
                boxesByPage[pageZeroIdx] = found
            }
        }
        return boxesByPage
    }
}

/**
 * Performs structural cleanup and post-redaction verification on regenerated PDF documents.
 */
object PdfSanitizationAuditor {

    data class AuditReport(
        val pages: Int,
        val extractedCharCount: Int,
        val annotationCount: Int,
        val hasMetadataStream: Boolean,
        val hasDocumentInfo: Boolean,
        val hasAcroForm: Boolean,
        val hasHiddenLayers: Boolean,
        val hasEmbeddedNames: Boolean,
        val leakedTerms: List<String>,
    ) {
        val passed: Boolean
            get() = extractedCharCount == 0 &&
                annotationCount == 0 &&
                !hasMetadataStream &&
                !hasDocumentInfo &&
                !hasAcroForm &&
                !hasHiddenLayers &&
                !hasEmbeddedNames &&
                leakedTerms.isEmpty()
    }

    /**
     * Removes annotations, form fields, catalog JS actions, OCG layers, embedded files,
     * XMP metadata, and info dictionaries prior to raster rendering.
     */
    fun stripInteractiveStructures(doc: PDDocument) {
        doc.documentInformation = PDDocumentInformation()
        val catalog = doc.documentCatalog
        catalog.metadata = null
        catalog.acroForm = null
        catalog.ocProperties = null
        catalog.openAction = null
        catalog.actions = null
        catalog.names = null
        for (i in 0 until doc.numberOfPages) {
            doc.getPage(i).annotations = emptyList()
        }
    }

    /**
     * Audits an output redacted PDF both structurally and against raw file bytes.
     */
    fun verifySanitizedOutput(
        outputFile: File,
        forbiddenTerms: List<String>,
        runTextStripper: Boolean = true,
    ): AuditReport {
        val rawBytesText = outputFile.readBytes().toString(StandardCharsets.ISO_8859_1)
        val rawUtf8Text = outputFile.readBytes().toString(StandardCharsets.UTF_8)

        PDDocument.load(outputFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            val extracted = if (runTextStripper) PDFTextStripper().getText(doc).trim() else ""
            val annotations = (0 until doc.numberOfPages).sumOf { doc.getPage(it).annotations.size }
            val info = doc.documentInformation
            val hasInfo = listOfNotNull(info.title, info.author, info.subject, info.keywords, info.creator, info.producer)
                .any { it.isNotBlank() }
            val catalog = doc.documentCatalog
            val leaked = forbiddenTerms
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .filter { term ->
                    extracted.contains(term, ignoreCase = true) ||
                        rawBytesText.contains(term, ignoreCase = true) ||
                        rawUtf8Text.contains(term, ignoreCase = true)
                }

            return AuditReport(
                pages = doc.numberOfPages,
                extractedCharCount = extracted.length,
                annotationCount = annotations,
                hasMetadataStream = catalog.metadata != null,
                hasDocumentInfo = hasInfo,
                hasAcroForm = catalog.cosObject.containsKey(COSName.ACRO_FORM),
                hasHiddenLayers = catalog.ocProperties != null,
                hasEmbeddedNames = catalog.names != null,
                leakedTerms = leaked,
            )
        }
    }
}

/**
 * Milestone 4B High-Risk Engine:
 * Irreversible PDF redaction via text-position matching, pre-clean stripping, page rasterization + blackout,
 * fresh PDF regeneration (dropping all text operators, annotations, forms, OCG layers, XMP & history),
 * and self-verification audit.
 */
class PdfRedactorEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-redact",
        title = "Secure PDF Redactor",
        subtitle = "Permanently scrub matching text/PII, flatten pages, and verify zero recovery",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isSensitive = true,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("pdf-text-extractor", "pdf-strip-metadata", "pdf-protect"),
        keywords = persistentListOf("redact", "redaction", "censor", "scrub", "pii", "flatten", "pdf", "security"),
        safetyNote = "Unlike visual black boxes, this regenerates a brand-new flattened PDF with underlying text operators, " +
            "comments, form fields, hidden OCG layers, XMP, and incremental history completely purged and audited.",
        options = persistentListOf(
            ToolOptionSpec.TextField(
                key = "terms",
                label = "Custom Terms to Redact (comma-separated)",
                defaultValue = "",
                placeholder = "e.g. John Doe, ACCT-1234, Confidential",
                isSensitive = true,
            ),
            ToolOptionSpec.Toggle("redact_emails", "Auto-redact email addresses", true),
            ToolOptionSpec.Toggle("redact_phones", "Auto-redact phone numbers", false),
            ToolOptionSpec.Toggle("redact_ids", "Auto-redact SSN / card numbers", true),
            ToolOptionSpec.Choice(
                key = "region_band",
                label = "Extra Blackout Band",
                defaultKey = "none",
                choices = listOf(
                    ChoiceItem("none", "None"),
                    ChoiceItem("top", "Top Header (20%)"),
                    ChoiceItem("bottom", "Bottom Footer (20%)"),
                ),
            ),
            ToolOptionSpec.Choice(
                key = "fidelity",
                label = "Rasterization Fidelity",
                defaultKey = "200",
                choices = listOf(
                    ChoiceItem("150", "Compact (150 DPI)"),
                    ChoiceItem("200", "Standard Print (200 DPI)"),
                    ChoiceItem("260", "High Crisp (260 DPI)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile
            ?: return ValidationResult.Invalid("Select a PDF file to redact securely.")
        if (single.file.detectedType != WrapKitFileType.PDF) {
            return ValidationResult.Invalid("Selected file is not a valid PDF.")
        }
        val opts = single.options
        val hasTerms = opts["terms"].orEmpty().split(',').any { it.isNotBlank() }
        val hasPii = (opts["redact_emails"]?.toBooleanStrictOrNull() ?: true) ||
            (opts["redact_phones"]?.toBooleanStrictOrNull() ?: false) ||
            (opts["redact_ids"]?.toBooleanStrictOrNull() ?: true)
        val hasBand = (opts["region_band"] ?: "none") != "none"
        if (!hasTerms && !hasPii && !hasBand) {
            return ValidationResult.Invalid("Enable at least one redaction rule or custom term in Options.")
        }
        return ValidationResult.Valid
    }

    @Suppress("NestedBlockDepth")
    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("No PDF provided.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)

        val opts = single.options
        val customTerms = opts["terms"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val redactEmails = opts["redact_emails"]?.toBooleanStrictOrNull() ?: true
        val redactPhones = opts["redact_phones"]?.toBooleanStrictOrNull() ?: false
        val redactIds = opts["redact_ids"]?.toBooleanStrictOrNull() ?: true
        val band = opts["region_band"] ?: "none"
        val targetDpi = (opts["fidelity"]?.toIntOrNull() ?: 200).coerceIn(120, 300)
        val dpiScale = targetDpi / 72f

        val srcTemp = context.workspace.allocateTempFile("redact_src", ".pdf")
        single.file.copyToFile(srcTemp)
        context.checkCancelled()

        val cleanedTemp = context.workspace.allocateTempFile("redact_clean", ".pdf")
        val outFile = context.workspace.allocateTempFile("redacted_final", ".pdf")
        val boxesByPage: Map<Int, List<NormalizedRect>>
        val totalPages: Int

        try {
            PDDocument.load(srcTemp, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                if (srcDoc.numberOfPages > context.policy.maxPdfPages) {
                    return ToolResult.Failure("PDF exceeds ${context.policy.maxPdfPages} page cap.", "PAGE_CAP")
                }
                context.progress.report(0.15f, "Scanning text spans for matches…")
                boxesByPage = PdfRedactionTargetFinder.findNormalizedBoxes(
                    doc = srcDoc,
                    customTerms = customTerms,
                    redactEmails = redactEmails,
                    redactPhones = redactPhones,
                    redactIds = redactIds,
                )
                totalPages = srcDoc.numberOfPages
                // Strip annotations, hidden OCG layers, interactive AcroForm & metadata before rendering
                PdfSanitizationAuditor.stripInteractiveStructures(srcDoc)
                srcDoc.save(cleanedTemp)
            }

            var paintedBoxesCount = 0
            val pfd = ParcelFileDescriptor.open(cleanedTemp, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { freshDoc ->
                        val blackPaint = Paint().apply {
                            color = Color.BLACK
                            style = Paint.Style.FILL
                        }
                        for (i in 0 until renderer.pageCount) {
                            context.checkCancelled()
                            context.progress.report(
                                0.2f + (0.65f * (i + 1).toFloat() / renderer.pageCount.coerceAtLeast(1)),
                                "Sanitizing & flattening page ${i + 1}/${renderer.pageCount}",
                            )
                            renderer.openPage(i).use { page ->
                                val ptW = page.width.toFloat()
                                val ptH = page.height.toFloat()
                                val bmpW = (ptW * dpiScale).roundToInt().coerceIn(300, 3000)
                                val bmpH = (ptH * dpiScale).roundToInt().coerceIn(300, 4000)
                                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val canvas = Canvas(bmp)
                                val pageBoxes = boxesByPage[i].orEmpty()
                                pageBoxes.forEach { nr ->
                                    paintedBoxesCount++
                                    canvas.drawRect(
                                        RectF(nr.left * bmpW, nr.top * bmpH, nr.right * bmpW, nr.bottom * bmpH),
                                        blackPaint,
                                    )
                                }
                                when (band) {
                                    "top" -> {
                                        paintedBoxesCount++
                                        canvas.drawRect(RectF(0f, 0f, bmpW.toFloat(), bmpH * 0.20f), blackPaint)
                                    }
                                    "bottom" -> {
                                        paintedBoxesCount++
                                        canvas.drawRect(RectF(0f, bmpH * 0.80f, bmpW.toFloat(), bmpH.toFloat()), blackPaint)
                                    }
                                }

                                val pdImg = if (targetDpi >= 240) {
                                    LosslessFactory.createFromImage(freshDoc, bmp)
                                } else {
                                    val jpg = ByteArrayOutputStream().apply {
                                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, this)
                                    }.toByteArray()
                                    JPEGFactory.createFromByteArray(freshDoc, jpg)
                                }
                                bmp.recycle()

                                val freshPage = PDPage(PDRectangle(ptW, ptH))
                                freshDoc.addPage(freshPage)
                                PDPageContentStream(freshDoc, freshPage).use { cs ->
                                    cs.drawImage(pdImg, 0f, 0f, ptW, ptH)
                                }
                            }
                        }
                        freshDoc.documentInformation = PDDocumentInformation()
                        freshDoc.save(outFile)
                    }
                }
            }

            context.progress.report(0.95f, "Verifying zero residual text or metadata…")
            val audit = PdfSanitizationAuditor.verifySanitizedOutput(outFile, customTerms)
            if (!audit.passed) {
                return ToolResult.Failure(
                    "Post-redaction security audit failed (leaked=${audit.leakedTerms}, textChars=${audit.extractedCharCount}). Output aborted.",
                    "REDACTION_AUDIT_FAILED",
                )
            }

            return ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(
                        GeneratedArtifact(
                            suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_redacted.pdf",
                            mimeType = "application/pdf",
                            file = outFile,
                            byteSize = outFile.length(),
                        ),
                    ),
                    headline = "Securely redacted & flattened $totalPages page(s) ($paintedBoxesCount boxes · 0 leaked chars)",
                    details = listOf(
                        MetricItem("Redactions", "$paintedBoxesCount"),
                        MetricItem("Residual Text", "${audit.extractedCharCount} chars"),
                        MetricItem("Annotations/XMP", "${audit.annotationCount} / Removed"),
                        MetricItem("Fidelity", "$targetDpi DPI"),
                    ),
                ),
            )
        } catch (e: Exception) {
            return ToolResult.Failure("PDF redaction failed: ${e.message}", "PDF_REDACT_ERROR")
        }
    }
}
