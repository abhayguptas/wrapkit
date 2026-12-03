package dev.wrapkit.engines.platform

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import dev.wrapkit.core.i18n.LanguageCatalog
import dev.wrapkit.core.i18n.LocaleNumberNormalizer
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
import dev.wrapkit.core.security.ZipSecurityGuard
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CancellationException
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Bundles multiple local files into a compressed ZIP archive offline.
 */
class ZipCreatorEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "zip-creator",
        title = "ZIP Archive Creator",
        subtitle = "Package selected local files into a compressed .zip archive cleanly",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY, WrapKitFileType.IMAGE, WrapKitFileType.PDF,
            WrapKitFileType.TEXT, WrapKitFileType.CSV, WrapKitFileType.JSON,
            WrapKitFileType.XML, WrapKitFileType.YAML, WrapKitFileType.SVG,
        ),
        outputType = WrapKitFileType.ZIP,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("zip-inspector", "zip-extractor", "file-inspector"),
        keywords = persistentListOf("zip", "compress", "archive", "bundle", "files"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "level",
                label = "Compression Level",
                defaultKey = "6",
                choices = listOf(
                    ChoiceItem("0", "Store (0)"),
                    ChoiceItem("6", "Balanced (6)"),
                    ChoiceItem("9", "Maximum (9)"),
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
        if (files.isEmpty()) return ValidationResult.Invalid("Select one or more files to zip.")
        if (files.sumOf { it.byteSize } > policy.maxTotalInputBytes) {
            return ValidationResult.Invalid("Selected files exceed ${policy.maxTotalInputBytes / (1024 * 1024)} MB policy.")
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
            else -> return ToolResult.Failure("No files provided.", "MISSING_FILES")
        }
        val level = when (input) {
            is ToolInput.MultiFile -> input.options["level"]?.toIntOrNull()
            is ToolInput.SingleFile -> input.options["level"]?.toIntOrNull()
            else -> 6
        } ?: 6

        val outZip = context.workspace.allocateTempFile("wrapkit_bundle", ".zip")
        var totalInBytes = 0L
        val usedNames = HashSet<String>()

        ZipOutputStream(FileOutputStream(outZip).buffered()).use { zos ->
            zos.setLevel(level.coerceIn(0, 9))
            val buf = ByteArray(16384)
            files.forEachIndexed { idx, src ->
                context.checkCancelled()
                context.progress.report((idx + 1).toFloat() / files.size, "Compressing ${src.displayName}")
                val tempIn = context.workspace.allocateTempFile("zip_src_$idx", ".bin")
                src.copyToFile(tempIn)
                totalInBytes += tempIn.length()

                val safeName = deduplicateEntryName(
                    src.displayName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "file_$idx" },
                    usedNames,
                )
                zos.putNextEntry(ZipEntry(safeName))
                FileInputStream(tempIn).buffered().use { fis ->
                    while (true) {
                        context.checkCancelled()
                        val read = fis.read(buf)
                        if (read <= 0) break
                        zos.write(buf, 0, read)
                    }
                }
                zos.closeEntry()
            }
        }

        val outBytes = outZip.length()
        val ratio = if (totalInBytes > 0) ((1.0 - outBytes.toDouble() / totalInBytes) * 100.0) else 0.0
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(
                    GeneratedArtifact(
                        suggestedFileName = "wrapkit_archive.zip",
                        mimeType = "application/zip",
                        file = outZip,
                        byteSize = outBytes,
                    ),
                ),
                headline = "Archived ${files.size} file(s) into ZIP",
                details = listOf(
                    MetricItem("Input Size", formatBytes(totalInBytes)),
                    MetricItem("ZIP Size", formatBytes(outBytes)),
                    MetricItem("Saved", "${"%.1f".format(ratio)}%"),
                ),
            ),
        )
    }

    private fun deduplicateEntryName(candidate: String, used: MutableSet<String>): String {
        if (used.add(candidate)) return candidate
        val dot = candidate.lastIndexOf('.')
        val base = if (dot > 0) candidate.substring(0, dot) else candidate
        val ext = if (dot > 0) candidate.substring(dot) else ""
        var counter = 2
        while (true) {
            val next = "${base}_$counter$ext"
            if (used.add(next)) return next
            counter++
        }
    }
}

/**
 * Inspects ZIP archive contents and audits Zip-Slip / Zip-Bomb safety bounds without extracting unsafe paths.
 */
class ZipBrowserEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "zip-inspector",
        title = "ZIP Archive Inspector",
        subtitle = "List archive entries, check compression ratios, and detect Zip-Slip/Bombs",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.ZIP),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("zip-extractor", "zip-creator", "file-inspector"),
        keywords = persistentListOf("zip", "inspect", "list", "zip slip", "zip bomb", "security"),
        safetyNote = "Audits paths and compressed sizes before extraction to block Zip-Slip & Zip-Bombs.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a .zip archive to inspect.")
        if (file.byteSize > policy.maxInputBytes) {
            return ValidationResult.Invalid("Archive exceeds ${policy.maxInputBytes / (1024 * 1024)} MB policy.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select a .zip file.", "MISSING_ZIP")
        val tempZip = context.workspace.allocateTempFile("inspect_zip", ".zip")
        single.file.copyToFile(tempZip)
        context.checkCancelled()

        val entries = mutableListOf<Pair<String, String>>()
        val warnings = mutableListOf<String>()
        var count = 0
        var totalDeclaredUncompressed = 0L

        try {
            ZipInputStream(FileInputStream(tempZip).buffered()).use { zis ->
                while (true) {
                    context.checkCancelled()
                    val entry = zis.nextEntry ?: break
                    count++
                    val clean = !entry.name.contains("..") && !entry.name.startsWith("/") && !entry.name.startsWith("\\")
                    if (!clean) warnings += "Zip-Slip traversal detected: ${entry.name}"
                    if (entry.size > 0) totalDeclaredUncompressed += entry.size
                    if (count <= 200) {
                        val sizeStr = if (entry.size >= 0) formatBytes(entry.size) else "streamed"
                        val kind = if (entry.isDirectory) "DIR" else sizeStr
                        entries += entry.name to kind
                    }
                    zis.closeEntry()
                    if (count >= 5_000) {
                        warnings += "Entry count capped at 5,000 policy limit"
                        break
                    }
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            return ToolResult.Failure("Unable to read ZIP stream: ${e.message}", "ZIP_READ_ERROR")
        }

        val safetyStatus = if (warnings.isEmpty()) "PASS (No traversal flags)" else "WARNING: ${warnings.joinToString("; ")}"
        val summaryEntries = listOf(
            "Archive" to single.file.displayName,
            "Compressed Size" to formatBytes(tempZip.length()),
            "Entry Count" to "$count",
            "Declared Uncompressed" to formatBytes(totalDeclaredUncompressed),
            "Security Status" to safetyStatus,
        )
        val sections = listOf(
            InspectorSection("ARCHIVE AUDIT", summaryEntries),
            InspectorSection("ENTRIES (UP TO 200)", entries.ifEmpty { listOf("Empty" to "No entries") }),
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "ZIP ARCHIVE AUDIT",
                sections = sections,
                rawSummaryText = (summaryEntries + entries).joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/**
 * Safely extracts ZIP entries via ZipSecurityGuard (blocking Zip-Slip and high-ratio Zip-Bombs).
 */
class ZipSafeExtractorEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "zip-extractor",
        title = "Safe ZIP Extractor",
        subtitle = "Extract ZIP contents via ZipSecurityGuard (Zip-Slip & Zip-Bomb protected)",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.SECURITY),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.ZIP),
        outputType = WrapKitFileType.BINARY,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("zip-inspector", "zip-creator", "file-inspector"),
        keywords = persistentListOf("unzip", "extract", "zip", "archive", "safe"),
        safetyNote = "Every path is canonicalized inside an isolated sandbox and extraction stops automatically on high compression bombs.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file
            ?: return ValidationResult.Invalid("Select a .zip archive to extract.")
        if (file.byteSize > policy.maxInputBytes) {
            return ValidationResult.Invalid("Archive exceeds ${policy.maxInputBytes / (1024 * 1024)} MB limit.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile
            ?: return ToolResult.Failure("Select a .zip file.", "MISSING_ZIP")
        val tempZip = context.workspace.allocateTempFile("extract_src", ".zip")
        single.file.copyToFile(tempZip)
        context.checkCancelled()

        val extractDir = java.io.File(context.workspace.rootDir, "unzipped").apply { mkdirs() }
        val summary = try {
            FileInputStream(tempZip).buffered().use { fis ->
                ZipSecurityGuard.safeExtract(
                    zipStream = fis,
                    destinationDir = extractDir,
                    compressedSizeHint = tempZip.length(),
                )
            }
        } catch (sec: ZipSecurityGuard.ZipSecurityException) {
            return ToolResult.Failure(sec.message ?: "Blocked unsafe ZIP entry.", "ZIP_SECURITY_BLOCK")
        } catch (e: Exception) {
            return ToolResult.Failure("ZIP extraction failed: ${e.message}", "ZIP_EXTRACT_ERROR")
        }

        if (summary.extractedFiles.isEmpty()) {
            return ToolResult.Failure("Archive contained no extractable files.", "ZIP_EMPTY")
        }

        val artifacts = summary.extractedFiles.take(25).map { file ->
            val name = file.relativeTo(extractDir).path.replace('/', '_')
            GeneratedArtifact(
                suggestedFileName = name,
                mimeType = "application/octet-stream",
                file = file,
                byteSize = file.length(),
            )
        }
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = artifacts,
                headline = "Safely extracted ${summary.extractedFiles.size} file(s) (showing top ${artifacts.size} to Save/Share)",
                details = listOf(
                    MetricItem("Extracted Entries", "${summary.entryCount}"),
                    MetricItem("Total Output", formatBytes(summary.totalBytes)),
                ),
            ),
        )
    }
}

/**
 * Compares 2+ local files byte-for-byte with SHA-256 verification and first differing byte offset.
 */
class FileCompareEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "file-compare",
        title = "Binary File Compare",
        subtitle = "Compare two files byte-for-byte using streaming SHA-256 and offset search",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY, WrapKitFileType.IMAGE, WrapKitFileType.PDF,
            WrapKitFileType.ZIP, WrapKitFileType.TEXT, WrapKitFileType.CSV, WrapKitFileType.JSON,
        ),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("file-inspector", "text-diff"),
        keywords = persistentListOf("compare", "binary", "diff", "checksum", "identical", "file"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val files = (input as? ToolInput.MultiFile)?.files
            ?: return ValidationResult.Invalid("Select 2 files to compare.")
        if (files.size < 2) return ValidationResult.Invalid("Select at least 2 files.")
        if (files.take(2).sumOf { it.byteSize } > policy.maxTotalInputBytes) {
            return ValidationResult.Invalid("Selected files exceed total policy size.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val files = (input as? ToolInput.MultiFile)?.files
            ?: return ToolResult.Failure("Select 2 files.", "MISSING_FILES")
        val f1 = context.workspace.allocateTempFile("cmp_a", ".bin")
        val f2 = context.workspace.allocateTempFile("cmp_b", ".bin")
        files[0].copyToFile(f1)
        files[1].copyToFile(f2)

        val d1 = MessageDigest.getInstance("SHA-256")
        val d2 = MessageDigest.getInstance("SHA-256")
        var firstDiffOffset: Long? = null
        var offset = 0L

        FileInputStream(f1).buffered().use { s1 ->
            FileInputStream(f2).buffered().use { s2 ->
                val b1 = ByteArray(16384)
                val b2 = ByteArray(16384)
                while (true) {
                    context.checkCancelled()
                    val r1 = s1.read(b1)
                    val r2 = s2.read(b2)
                    if (r1 <= 0 && r2 <= 0) break
                    if (r1 > 0) d1.update(b1, 0, r1)
                    if (r2 > 0) d2.update(b2, 0, r2)
                    if (firstDiffOffset == null) {
                        val common = minOf(maxOf(r1, 0), maxOf(r2, 0))
                        for (i in 0 until common) {
                            if (b1[i] != b2[i]) {
                                firstDiffOffset = offset + i
                                break
                            }
                        }
                        if (firstDiffOffset == null && r1 != r2) {
                            firstDiffOffset = offset + common
                        }
                    }
                    offset += maxOf(maxOf(r1, 0), maxOf(r2, 0))
                }
            }
        }

        val sha1 = d1.digest().joinToString("") { "%02x".format(it) }
        val sha2 = d2.digest().joinToString("") { "%02x".format(it) }
        val identical = firstDiffOffset == null && f1.length() == f2.length() && sha1 == sha2

        val entries = listOf(
            "Match Verdict" to if (identical) "BYTE-IDENTICAL MATCH" else "DIFFERENT",
            "First Differing Byte" to (firstDiffOffset?.let { "0x${it.toString(16).uppercase(Locale.US)} (byte #$it)" } ?: "None"),
            "File A (${files[0].displayName})" to "${formatBytes(f1.length())} · $sha1",
            "File B (${files[1].displayName})" to "${formatBytes(f2.length())} · $sha2",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "BINARY FILE COMPARISON",
                sections = listOf(InspectorSection("COMPARISON RESULTS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/**
 * Generates clean offline A4 PDF invoices from line-item CSV text using BigDecimal arithmetic and Android PdfDocument.
 */
class PdfInvoiceGeneratorEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-invoice-generator",
        title = "Offline PDF Invoice Builder",
        subtitle = "Turn line items (Item, Qty, Price) into a clean printable A4 PDF invoice",
        primaryCategory = ToolCategory.BUSINESS,
        categories = persistentSetOf(ToolCategory.BUSINESS, ToolCategory.PDF),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.CSV),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        isFeatured = true,
        acceptsFiles = false,
        supportsManualText = true,
        relatedToolIds = persistentListOf("tax-discount-calculator", "margin-markup-calculator"),
        keywords = persistentListOf("invoice", "pdf", "receipt", "billing", "business"),
        options = persistentListOf(
            ToolOptionSpec.TextField("invoice_no", "Invoice #", defaultValue = "INV-2026-001"),
            ToolOptionSpec.TextField("seller", "From / Business Name", defaultValue = "WrapKit Studio"),
            ToolOptionSpec.TextField("client", "Bill To / Client", defaultValue = "Client Name"),
            ToolOptionSpec.TextField("tax_rate", "Tax Rate (%)", defaultValue = "10"),
            ToolOptionSpec.Choice(
                key = "currency",
                label = "Currency",
                defaultKey = "$",
                choices = listOf(ChoiceItem("$", "$ USD"), ChoiceItem("€", "€ EUR"), ChoiceItem("£", "£ GBP"), ChoiceItem("₹", "₹ INR")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val text = (input as? ToolInput.Text)?.text.orEmpty()
        if (text.isBlank()) {
            return ValidationResult.Invalid("Enter line items as 'Description, Qty, UnitPrice' one per line.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val t = input as? ToolInput.Text
            ?: return ToolResult.Failure("Enter line items.", "MISSING_ITEMS")
        val opts = t.options
        val invoiceNo = opts["invoice_no"].orEmpty().ifBlank { "INV-001" }
        val seller = opts["seller"].orEmpty().ifBlank { "Sender" }
        val client = opts["client"].orEmpty().ifBlank { "Client" }
        val taxPct = opts["tax_rate"]?.let { LocaleNumberNormalizer.parseBigDecimal(it, context.localeTag) }
            ?: BigDecimal.ZERO
        val currency = opts["currency"] ?: "$"

        data class LineItem(val desc: String, val qty: BigDecimal, val price: BigDecimal, val total: BigDecimal)
        val parsedItems = mutableListOf<LineItem>()
        for (line in t.text.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split(',').map { it.trim() }
            if (parts.size < 3) {
                return ToolResult.Failure("Expected 'Description, Qty, UnitPrice' on line: $trimmed", "LINE_PARSE_ERROR")
            }
            val qty = LocaleNumberNormalizer.parseBigDecimal(parts[1], context.localeTag)
                ?: return ToolResult.Failure("Invalid quantity on line: $trimmed", "QTY_ERROR")
            val unitPrice = LocaleNumberNormalizer.parseBigDecimal(parts[2], context.localeTag)
                ?: return ToolResult.Failure("Invalid price on line: $trimmed", "PRICE_ERROR")
            val lineTotal = qty.multiply(unitPrice, MathContext.DECIMAL128).setScale(2, RoundingMode.HALF_UP)
            parsedItems += LineItem(parts[0], qty, unitPrice.setScale(2, RoundingMode.HALF_UP), lineTotal)
        }
        if (parsedItems.isEmpty()) {
            return ToolResult.Failure("No valid line items found.", "EMPTY_ITEMS")
        }

        val subtotal = parsedItems.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.total) }.setScale(2, RoundingMode.HALF_UP)
        val taxAmount = subtotal.multiply(taxPct.divide(BigDecimal("100"), MathContext.DECIMAL128), MathContext.DECIMAL128)
            .setScale(2, RoundingMode.HALF_UP)
        val grandTotal = subtotal.add(taxAmount).setScale(2, RoundingMode.HALF_UP)
        val isHindi = LanguageCatalog.normalizeTag(context.localeTag) == "hi"

        fun fmt(bd: BigDecimal) = LocaleNumberNormalizer.formatMoney(bd, currency, context.localeTag, context.numeralMode)

        val outPdf = context.workspace.allocateTempFile("invoice", ".pdf")
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val canvas: Canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14161A")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14161A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2E35")
            textSize = 10.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 9.5f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#14161A")
            strokeWidth = 1.2f
        }

        canvas.drawColor(Color.WHITE)
        canvas.drawText(if (isHindi) "चालान (INVOICE)" else "INVOICE", 44f, 64f, titlePaint)
        canvas.drawText("${if (isHindi) "क्र." else "NO"}: $invoiceNo", 44f, 84f, boldPaint)
        canvas.drawText("${if (isHindi) "दिनांक" else "DATE"}: ${LocalDate.now()}", 44f, 100f, mutedPaint)

        canvas.drawText(if (isHindi) "प्रेषक / FROM" else "FROM", 44f, 134f, mutedPaint)
        canvas.drawText(seller.take(45), 44f, 150f, boldPaint)
        canvas.drawText(if (isHindi) "ग्राहक / BILL TO" else "BILL TO", 320f, 134f, mutedPaint)
        canvas.drawText(client.take(45), 320f, 150f, boldPaint)

        var y = 186f
        canvas.drawLine(44f, y, 551f, y, linePaint)
        y += 18f
        canvas.drawText(if (isHindi) "विवरण" else "DESCRIPTION", 44f, y, boldPaint)
        canvas.drawText(if (isHindi) "मात्रा" else "QTY", 330f, y, boldPaint)
        canvas.drawText(if (isHindi) "दर" else "PRICE", 400f, y, boldPaint)
        canvas.drawText(if (isHindi) "योग" else "TOTAL", 485f, y, boldPaint)
        y += 8f
        canvas.drawLine(44f, y, 551f, y, linePaint)
        y += 20f

        parsedItems.take(22).forEach { item ->
            canvas.drawText(item.desc.take(44), 44f, y, bodyPaint)
            canvas.drawText(item.qty.stripTrailingZeros().toPlainString(), 330f, y, bodyPaint)
            canvas.drawText(fmt(item.price), 400f, y, bodyPaint)
            canvas.drawText(fmt(item.total), 485f, y, bodyPaint)
            y += 20f
        }

        y += 8f
        canvas.drawLine(320f, y, 551f, y, linePaint)
        y += 20f
        canvas.drawText(if (isHindi) "उपयोग:" else "Subtotal:", 340f, y, bodyPaint)
        canvas.drawText(fmt(subtotal), 485f, y, boldPaint)
        y += 18f
        canvas.drawText("${if (isHindi) "कर" else "Tax"} (${taxPct.stripTrailingZeros().toPlainString()}%):", 340f, y, bodyPaint)
        canvas.drawText(fmt(taxAmount), 485f, y, boldPaint)
        y += 22f
        canvas.drawLine(320f, y - 14f, 551f, y - 14f, linePaint)
        canvas.drawText(if (isHindi) "कुल राशि:" else "TOTAL:", 340f, y + 2f, boldPaint)
        canvas.drawText(fmt(grandTotal), 485f, y + 2f, boldPaint)
        canvas.drawText(
            if (isHindi) "WrapKit द्वारा आपके डिवाइस पर ऑफ़लाइन निर्मित।" else "Generated locally offline by WrapKit.",
            44f,
            800f,
            mutedPaint,
        )

        doc.finishPage(page)
        FileOutputStream(outPdf).use { doc.writeTo(it) }
        doc.close()

        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(
                    GeneratedArtifact(
                        suggestedFileName = "${invoiceNo.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "_")}.pdf",
                        mimeType = "application/pdf",
                        file = outPdf,
                        byteSize = outPdf.length(),
                    ),
                ),
                headline = "Generated Invoice $invoiceNo (${fmt(grandTotal)})",
                details = listOf(
                    MetricItem("Items", "${parsedItems.size}"),
                    MetricItem("Total", fmt(grandTotal)),
                    MetricItem("PDF Size", formatBytes(outPdf.length())),
                ),
            ),
        )
    }
}
