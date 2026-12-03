package dev.wrapkit.engines.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.re2j.Pattern
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.util.Matrix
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
import dev.wrapkit.core.security.MarkupSanitizer
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// ------------------------- FILES (+5) -------------------------

/** Verifies file integrity against a pasted SHA-256 / SHA-512 / MD5 / CRC32 checksum or manifest. */
class FileChecksumVerifyEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "file-checksum-verify",
        title = "Checksum Verifier",
        subtitle = "Verify a local file against pasted SHA-256, SHA-512, MD5, or CRC32 digests",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY, WrapKitFileType.ZIP, WrapKitFileType.PDF, WrapKitFileType.IMAGE,
            WrapKitFileType.TEXT, WrapKitFileType.VIDEO, WrapKitFileType.AUDIO,
        ),
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Checksums & Diff",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("checksum", "verify", "sha256", "md5", "crc32", "integrity"),
        options = persistentListOf(
            ToolOptionSpec.TextField("expected", "Expected Hash (optional)", defaultValue = "", placeholder = "Paste hex digest or SHA256SUMS line"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a file to verify.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing file.", "MISSING_FILE")
        val tmp = context.workspace.allocateTempFile("cksum_in", ".bin")
        single.file.copyToFile(tmp)

        val sha256 = MessageDigest.getInstance("SHA-256")
        val sha512 = MessageDigest.getInstance("SHA-512")
        val md5 = MessageDigest.getInstance("MD5")
        val crc = CRC32()
        val buf = ByteArray(16_384)
        tmp.inputStream().use { ins ->
            while (true) {
                context.checkCancelled()
                val n = ins.read(buf)
                if (n <= 0) break
                sha256.update(buf, 0, n)
                sha512.update(buf, 0, n)
                md5.update(buf, 0, n)
                crc.update(buf, 0, n)
            }
        }
        val d256 = sha256.digest().toHexStr()
        val d512 = sha512.digest().toHexStr()
        val dMd5 = md5.digest().toHexStr()
        val dCrc = String.format(Locale.US, "%08x", crc.value)

        val expectedRaw = single.options["expected"].orEmpty().trim().lowercase(Locale.US)
        val expectedHex = Regex("[0-9a-f]{8,128}").find(expectedRaw)?.value
        val status = when {
            expectedHex == null -> "No expected digest pasted (computed hashes below)"
            constantTimeHexMatch(expectedHex, d256) -> "MATCH (SHA-256 verified)"
            constantTimeHexMatch(expectedHex, d512) -> "MATCH (SHA-512 verified)"
            constantTimeHexMatch(expectedHex, dMd5) -> "MATCH (MD5 verified)"
            constantTimeHexMatch(expectedHex, dCrc) -> "MATCH (CRC32 verified)"
            else -> "MISMATCH — digest does not match this file"
        }

        val entries = listOf(
            "Verification Status" to status,
            "File Size" to formatBytes(single.file.byteSize),
            "SHA-256" to d256,
            "SHA-512" to d512,
            "MD5 (Legacy)" to dMd5,
            "CRC32" to dCrc,
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "FILE CHECKSUM VERIFICATION",
                sections = listOf(InspectorSection("DIGESTS (${single.file.displayName})", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun constantTimeHexMatch(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.encodeToByteArray(), b.encodeToByteArray())

    private fun ByteArray.toHexStr(): String = joinToString("") { String.format(Locale.US, "%02x", it) }
}

/** Streams multiple selected files via SHA-256 to identify exact duplicates and reclaimable bytes. */
class DuplicateFileFinderEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "duplicate-file-finder",
        title = "Duplicate File Detector",
        subtitle = "Compare multi-selected files by byte size and SHA-256 to flag exact copies",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY, WrapKitFileType.IMAGE, WrapKitFileType.PDF,
            WrapKitFileType.TEXT, WrapKitFileType.ZIP, WrapKitFileType.VIDEO, WrapKitFileType.AUDIO,
        ),
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Archives & Cleanup",
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("duplicate", "dedup", "identical", "sha256", "files"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val multi = input as? ToolInput.MultiFile ?: return ValidationResult.Invalid("Select 2 or more files to compare.")
        if (multi.files.size < 2) return ValidationResult.Invalid("Pick at least 2 files.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val multi = input as? ToolInput.MultiFile ?: return ToolResult.Failure("Multi-file input needed.", "MISSING_MULTI")
        val byHash = linkedMapOf<String, MutableList<Pair<String, Long>>>()
        val buf = ByteArray(16_384)
        multi.files.forEachIndexed { idx, src ->
            context.checkCancelled()
            val tmp = context.workspace.allocateTempFile("dup_$idx", ".bin")
            src.copyToFile(tmp)
            val md = MessageDigest.getInstance("SHA-256")
            tmp.inputStream().use { ins ->
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            val hex = md.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
            byHash.getOrPut(hex) { mutableListOf() }.add(src.displayName to src.byteSize)
        }

        val dupGroups = byHash.filterValues { it.size > 1 }
        val reclaimable = dupGroups.values.sumOf { grp -> grp.drop(1).sumOf { it.second } }
        val summaryEntries = listOf(
            "Files Scanned" to "${multi.files.size}",
            "Duplicate Groups" to "${dupGroups.size}",
            "Reclaimable Space" to formatBytes(reclaimable),
        )
        val groupEntries = if (dupGroups.isEmpty()) {
            listOf("Result" to "All ${multi.files.size} files are byte-unique.")
        } else {
            dupGroups.entries.mapIndexed { idx, (hash, items) ->
                "Group #${idx + 1} (${hash.take(12)}…)" to items.joinToString(" == ") { "${it.first} (${formatBytes(it.second)})" }
            }
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "DUPLICATE FILE SCAN",
                sections = listOf(
                    InspectorSection("SUMMARY", summaryEntries),
                    InspectorSection("MATCHES", groupEntries),
                ),
                rawSummaryText = (summaryEntries + groupEntries).joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}

/** Renders an indented ASCII directory tree and per-extension size table for a ZIP archive. */
class ZipTreeViewerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "zip-tree-viewer",
        title = "ZIP Directory Tree",
        subtitle = "Build a clean hierarchical ASCII tree and file-extension size audit of any ZIP",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.ZIP),
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Archives & Cleanup",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("zip", "tree", "directory", "structure", "archive"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val file = (input as? ToolInput.SingleFile)?.file ?: return ValidationResult.Invalid("Select a .zip archive.")
        if (file.detectedType != WrapKitFileType.ZIP) return ValidationResult.Invalid("Select a valid .zip file.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing ZIP.", "MISSING_ZIP")
        val tempZip = context.workspace.allocateTempFile("tree_zip", ".zip")
        single.file.copyToFile(tempZip)

        val entries = mutableListOf<Pair<String, Long>>()
        val extTotals = linkedMapOf<String, Long>()
        try {
            ZipInputStream(FileInputStream(tempZip).buffered()).use { zis ->
                while (entries.size < 2_500) {
                    context.checkCancelled()
                    val entry = zis.nextEntry ?: break
                    val size = entry.size.coerceAtLeast(0L)
                    entries += entry.name to size
                    if (!entry.isDirectory) {
                        val ext = entry.name.substringAfterLast('/', entry.name).substringAfterLast('.', "(none)").lowercase(Locale.US)
                        extTotals[ext] = (extTotals[ext] ?: 0L) + size
                    }
                    zis.closeEntry()
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            return ToolResult.Failure("Failed to inspect ZIP: ${e.message}", "ZIP_TREE_ERR")
        }

        val sorted = entries.sortedBy { it.first }
        val treeText = buildString {
            appendLine("${single.file.displayName}/")
            sorted.take(400).forEach { (path, size) ->
                val depth = path.trimEnd('/').count { it == '/' }
                val leaf = path.trimEnd('/').substringAfterLast('/')
                val indent = "│  ".repeat(depth)
                val suffix = if (path.endsWith("/")) "/" else " (${formatBytes(size)})"
                appendLine("$indent├─ $leaf$suffix")
            }
            if (extTotals.isNotEmpty()) {
                appendLine()
                appendLine("SIZE BY EXTENSION:")
                extTotals.entries.sortedByDescending { it.value }.take(15).forEach { (ext, sz) ->
                    appendLine(String.format(Locale.US, "  .%-12s %s", ext, formatBytes(sz)))
                }
            }
        }.trim()
        return ToolResult.Success(
            ToolOutput.TextResult(treeText, formatLabel = "ZIP TREE", metrics = listOf(MetricItem("Entries", "${entries.size}"))),
        )
    }
}

/** Detects/removes UTF-8 BOMs, normalizes CRLF vs LF line endings, and trims trailing spaces on files. */
class LineEndingBomFixerEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "line-ending-bom-fixer",
        title = "Line Ending & BOM Normalizer",
        subtitle = "Audit UTF-8 BOMs and convert CRLF <-> LF line endings on code/text files cleanly",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.DEVELOPER, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.TEXT, WrapKitFileType.JSON, WrapKitFileType.XML, WrapKitFileType.CSV,
            WrapKitFileType.MARKDOWN, WrapKitFileType.YAML, WrapKitFileType.SVG,
        ),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Archives & Cleanup",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("crlf", "lf", "bom", "utf8", "line ending", "unix", "windows"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "eol",
                label = "Target Line Ending",
                defaultKey = "lf",
                choices = listOf(ChoiceItem("lf", "LF (Unix / Android / macOS)"), ChoiceItem("crlf", "CRLF (Windows)")),
            ),
            ToolOptionSpec.Toggle("strip_bom", "Remove UTF-8 BOM (EF BB BF)", true),
            ToolOptionSpec.Toggle("trim_trailing", "Trim trailing whitespace", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a text or code file.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing file.", "MISSING_FILE")
        val bytes = single.file.openBytes()
        val hasBom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        var text = (if (hasBom && single.options["strip_bom"]?.toBooleanStrictOrNull() != false) bytes.copyOfRange(3, bytes.size) else bytes)
            .decodeToString()
        val crlfCount = Regex("\r\n").findAll(text).count()
        val trimTrailing = single.options["trim_trailing"]?.toBooleanStrictOrNull() ?: true
        val targetEol = if (single.options["eol"] == "crlf") "\r\n" else "\n"

        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        text = lines.joinToString(targetEol) { if (trimTrailing) it.trimEnd() else it }

        val outFile = context.workspace.allocateTempFile("eol_fixed", ".txt")
        outFile.writeText(text)
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact(single.file.displayName, "text/plain", outFile, outFile.length())),
                headline = "Normalized to ${targetEol.let { if (it == "\r\n") "CRLF" else "LF" }} (BOM present: $hasBom, CRLF replaced: $crlfCount)",
                details = listOf(MetricItem("Lines", "${lines.size}"), MetricItem("Size", formatBytes(outFile.length()))),
            ),
        )
    }
}

/** Batch-renames multiple picked files via prefix, suffix, sequential counter, or RE2/J replace and exports a ZIP. */
class BatchRenamePreviewEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "batch-rename-preview",
        title = "Batch File Renamer & Zipper",
        subtitle = "Apply prefix, numbering (001_), and RE2/J regex renaming into a renamed ZIP",
        primaryCategory = ToolCategory.FILES,
        categories = persistentSetOf(ToolCategory.FILES, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY, WrapKitFileType.IMAGE, WrapKitFileType.PDF,
            WrapKitFileType.TEXT, WrapKitFileType.CSV, WrapKitFileType.JSON,
        ),
        outputType = WrapKitFileType.ZIP,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Archives & Cleanup",
        acceptsFiles = true,
        acceptsMultipleFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("rename", "batch", "prefix", "sequence", "regex", "zip"),
        options = persistentListOf(
            ToolOptionSpec.TextField("prefix", "Prefix", defaultValue = "", placeholder = "e.g. scan_"),
            ToolOptionSpec.TextField("find_regex", "RE2/J Find Pattern (optional)", defaultValue = "", placeholder = "e.g. \\s+"),
            ToolOptionSpec.TextField("replace_with", "Replace With", defaultValue = "_", placeholder = "_"),
            ToolOptionSpec.Toggle("add_index", "Append 3-digit counter (_001)", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val multi = input as? ToolInput.MultiFile ?: return ValidationResult.Invalid("Select files to batch rename.")
        if (multi.files.isEmpty()) return ValidationResult.Invalid("Pick one or more files.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val multi = input as? ToolInput.MultiFile ?: return ToolResult.Failure("Multi-file required.", "MISSING_MULTI")
        val prefix = multi.options["prefix"].orEmpty()
        val findPattern = multi.options["find_regex"].orEmpty()
        val replaceWith = multi.options["replace_with"].orEmpty()
        val addCounter = multi.options["add_index"]?.toBooleanStrictOrNull() ?: true
        val compiled = if (findPattern.isNotEmpty()) {
            runCatching { Pattern.compile(findPattern) }.getOrElse {
                return ToolResult.Failure("Invalid RE2/J find pattern: ${it.message}", "RENAME_REGEX_ERR")
            }
        } else null

        val zipFile = context.workspace.allocateTempFile("renamed_bundle", ".zip")
        val seenNames = hashSetOf<String>()
        ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zos ->
            multi.files.forEachIndexed { idx, src ->
                context.checkCancelled()
                val rawName = src.displayName.replace('/', '_')
                val dot = rawName.lastIndexOf('.')
                val stem = if (dot > 0) rawName.substring(0, dot) else rawName
                val ext = if (dot > 0) rawName.substring(dot) else ""
                val replacedStem = compiled?.matcher(stem)?.replaceAll(replaceWith) ?: stem
                val counterPart = if (addCounter) String.format(Locale.US, "_%03d", idx + 1) else ""
                var candidate = "$prefix$replacedStem$counterPart$ext"
                while (!seenNames.add(candidate)) candidate = "${idx + 1}_$candidate"

                val tmp = context.workspace.allocateTempFile("rn_$idx", ".bin")
                src.copyToFile(tmp)
                zos.putNextEntry(ZipEntry(candidate))
                tmp.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("renamed_files.zip", "application/zip", zipFile, zipFile.length())),
                headline = "Bundled ${multi.files.size} renamed files cleanly",
                details = listOf(MetricItem("Files", "${multi.files.size}"), MetricItem("ZIP Size", formatBytes(zipFile.length()))),
            ),
        )
    }
}

// ------------------------- PDF (+5) -------------------------

/** Vector-draws user hand-drawn ink signatures from Workbench signature pad onto a PDF page cleanly. */
class PdfDrawSignEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-draw-sign",
        title = "Draw & Sign PDF",
        subtitle = "Sketch a handwritten signature directly on-device and stamp vector ink onto a PDF",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Annotate & Sign",
        isFeatured = true,
        acceptsFiles = true,
        supportsManualText = false,
        relatedToolIds = persistentListOf("pdf-watermark", "pdf-page-numbers"),
        keywords = persistentListOf("sign", "signature", "draw", "ink", "pdf", "contract"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("page_num", "Page Number", 1, 200, defaultValue = 1),
            ToolOptionSpec.Choice(
                key = "corner",
                label = "Placement Position",
                defaultKey = "bottom_right",
                choices = listOf(
                    ChoiceItem("bottom_right", "Bottom Right"),
                    ChoiceItem("bottom_left", "Bottom Left"),
                    ChoiceItem("bottom_center", "Bottom Center"),
                ),
            ),
            ToolOptionSpec.IntSlider("width_pt", "Signature Width (pt)", 80, 260, step = 10, defaultValue = 160),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val single = input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a PDF to sign.")
        if (single.file.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Select a valid PDF file.")
        if (single.options["signature_strokes"].isNullOrBlank()) {
            return ValidationResult.Invalid("Draw your signature in the Signature Pad above before signing.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing PDF.", "MISSING_PDF")
        val strokesRaw = single.options["signature_strokes"].orEmpty()
        val strokes = strokesRaw.split('|').mapNotNull { strokeStr ->
            val pts = strokeStr.split(';').mapNotNull { pt ->
                val xy = pt.split(',')
                if (xy.size == 2) xy[0].toFloatOrNull()?.let { x -> xy[1].toFloatOrNull()?.let { y -> x to y } } else null
            }
            if (pts.isEmpty()) null else pts
        }
        if (strokes.isEmpty()) {
            return ToolResult.Failure("Draw at least one ink stroke in the Signature Pad.", "EMPTY_SIGNATURE")
        }

        PdfBoxInitializer.ensureInit(appContext)
        val srcFile = context.workspace.allocateTempFile("sign_in", ".pdf")
        single.file.copyToFile(srcFile)
        val outFile = context.workspace.allocateTempFile("signed", ".pdf")
        return try {
            PDDocument.load(srcFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val totalPages = doc.numberOfPages
                val targetIdx = ((single.options["page_num"]?.toIntOrNull() ?: totalPages).coerceIn(1, maxOf(1, totalPages))) - 1
                val page = doc.getPage(targetIdx)
                val box = page.cropBox ?: page.mediaBox
                val sigW = (single.options["width_pt"]?.toFloatOrNull() ?: 160f).coerceIn(60f, box.width * 0.7f)
                val sigH = sigW * 0.42f
                val ox = when (single.options["corner"]) {
                    "bottom_left" -> box.lowerLeftX + 44f
                    "bottom_center" -> box.lowerLeftX + (box.width - sigW) / 2f
                    else -> box.lowerLeftX + box.width - sigW - 44f
                }
                val oy = box.lowerLeftY + 48f

                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setStrokingColor(20, 22, 26)
                    cs.setLineWidth(2.1f)
                    cs.setLineCapStyle(1)
                    cs.setLineJoinStyle(1)
                    strokes.forEach { pts ->
                        val first = pts.first()
                        cs.moveTo(ox + first.first * sigW, oy + (1f - first.second) * sigH)
                        if (pts.size == 1) {
                            cs.lineTo(ox + first.first * sigW + 0.5f, oy + (1f - first.second) * sigH)
                        } else {
                            pts.drop(1).forEach { (nx, ny) ->
                                cs.lineTo(ox + nx * sigW, oy + (1f - ny) * sigH)
                            }
                        }
                        cs.stroke()
                    }
                }
                doc.save(outFile)
            }
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_signed.pdf", "application/pdf", outFile, outFile.length())),
                    headline = "Stamped vector signature onto PDF cleanly",
                    details = listOf(MetricItem("Strokes", "${strokes.size}"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            ToolResult.Failure("Failed to sign PDF: ${e.message}", "PDF_SIGN_ERR")
        }
    }
}

/** Stamps vector page numbers ("Page X of Y") or Bates document stamps across all pages of a PDF. */
class PdfPageNumbersEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-page-numbers",
        title = "PDF Page Numbers & Bates",
        subtitle = "Add vector page numbering or sequential Bates stamps across every PDF page",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Annotate & Sign",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("page number", "bates", "pdf", "footer", "header"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "format",
                label = "Label Style",
                defaultKey = "page_of",
                choices = listOf(
                    ChoiceItem("page_of", "Page 1 of N"),
                    ChoiceItem("num_only", "1 / N"),
                    ChoiceItem("bates", "Bates Prefix-0001"),
                ),
            ),
            ToolOptionSpec.TextField("prefix", "Bates Prefix", defaultValue = "DOC", placeholder = "DOC"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val f = (input as? ToolInput.SingleFile)?.file ?: return ValidationResult.Invalid("Select a PDF file.")
        if (f.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Select a valid PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing PDF.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val srcFile = context.workspace.allocateTempFile("pnum_in", ".pdf")
        single.file.copyToFile(srcFile)
        val outFile = context.workspace.allocateTempFile("pnum_out", ".pdf")
        val style = single.options["format"] ?: "page_of"
        val prefix = single.options["prefix"].orEmpty().ifBlank { "DOC" }

        return try {
            var count = 0
            PDDocument.load(srcFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val total = doc.numberOfPages
                count = total
                for (i in 0 until total) {
                    context.checkCancelled()
                    val page = doc.getPage(i)
                    val box = page.cropBox ?: page.mediaBox
                    val label = when (style) {
                        "num_only" -> "${i + 1} / $total"
                        "bates" -> String.format(Locale.US, "%s-%04d", prefix, i + 1)
                        else -> "Page ${i + 1} of $total"
                    }
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 10f)
                        cs.setNonStrokingColor(60, 65, 75)
                        val textW = PDType1Font.HELVETICA.getStringWidth(label) / 1000f * 10f
                        cs.newLineAtOffset(box.lowerLeftX + (box.width - textW) / 2f, box.lowerLeftY + 22f)
                        cs.showText(label)
                        cs.endText()
                    }
                }
                doc.save(outFile)
            }
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(GeneratedArtifact("${single.file.displayName.substringBeforeLast('.')}_numbered.pdf", "application/pdf", outFile, outFile.length())),
                    headline = "Stamped page numbers on all $count pages",
                    details = listOf(MetricItem("Pages", "$count"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            ToolResult.Failure("Failed to stamp page numbers: ${e.message}", "PDF_NUM_ERR")
        }
    }
}

/** Extracts all embedded raster image XObjects out of a PDF cleanly into PNGs and a ZIP bundle. */
class PdfExtractImagesEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-extract-images",
        title = "Extract PDF Images",
        subtitle = "Dump embedded raster image objects out of a PDF directly to PNG + ZIP",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.IMAGES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.ZIP,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Extract & Convert",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("extract", "images", "pdf", "dump", "pictures"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val f = (input as? ToolInput.SingleFile)?.file ?: return ValidationResult.Invalid("Select a PDF file.")
        if (f.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Select a valid PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing PDF.", "MISSING_PDF")
        PdfBoxInitializer.ensureInit(appContext)
        val srcFile = context.workspace.allocateTempFile("pimg_in", ".pdf")
        single.file.copyToFile(srcFile)
        val zipFile = context.workspace.allocateTempFile("pdf_images", ".zip")
        val extracted = mutableListOf<GeneratedArtifact>()

        return try {
            PDDocument.load(srcFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zos ->
                    var count = 0
                    for (pIdx in 0 until doc.numberOfPages) {
                        val res = doc.getPage(pIdx).resources ?: continue
                        for (name in res.xObjectNames) {
                            context.checkCancelled()
                            val xo = res.getXObject(name)
                            if (xo is PDImageXObject && count < 100) {
                                count++
                                val bmp = xo.image ?: continue
                                val imgName = "page${pIdx + 1}_img$count.png"
                                val imgFile = context.workspace.allocateTempFile("xobj_$count", ".png")
                                FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                bmp.recycle()
                                zos.putNextEntry(ZipEntry(imgName))
                                imgFile.inputStream().use { it.copyTo(zos) }
                                zos.closeEntry()
                                extracted += GeneratedArtifact(imgName, "image/png", imgFile, imgFile.length())
                            }
                        }
                    }
                }
            }
            if (extracted.isEmpty()) return ToolResult.Failure("No embedded raster images found inside this PDF.", "PDF_NO_IMAGES")
            val zipArtifact = GeneratedArtifact(
                suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_images.zip",
                mimeType = "application/zip",
                file = zipFile,
                byteSize = zipFile.length(),
            )
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(zipArtifact) + extracted.take(12),
                    headline = "Extracted ${extracted.size} embedded image(s) from PDF",
                    details = listOf(MetricItem("Images", "${extracted.size}"), MetricItem("ZIP Size", formatBytes(zipFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            ToolResult.Failure("PDF image extraction failed: ${e.message}", "PDF_IMG_ERR")
        }
    }
}

/** Imposes PDF pages 2-up (side-by-side) or 4-up (2x2) onto A4 handout sheets cleanly via LayerUtility. */
class PdfNupSheetEngine(
    private val appContext: Context,
) : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "pdf-nup-sheet",
        title = "PDF 2-Up / 4-Up Handout",
        subtitle = "Combine 2 or 4 pages onto a single A4 sheet for compact printing",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.PDF),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Organize & Compress",
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("nup", "2-up", "4-up", "handout", "booklet", "print", "pdf"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "layout",
                label = "Pages per Sheet",
                defaultKey = "2",
                choices = listOf(ChoiceItem("2", "2-Up Landscape"), ChoiceItem("4", "4-Up Portrait (2×2)")),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val f = (input as? ToolInput.SingleFile)?.file ?: return ValidationResult.Invalid("Select a PDF file.")
        if (f.detectedType != WrapKitFileType.PDF) return ValidationResult.Invalid("Select a valid PDF.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing PDF.", "MISSING_PDF")
        val perSheet = if (single.options["layout"] == "4") 4 else 2
        PdfBoxInitializer.ensureInit(appContext)
        val srcFile = context.workspace.allocateTempFile("nup_in", ".pdf")
        single.file.copyToFile(srcFile)
        val outFile = context.workspace.allocateTempFile("nup_out", ".pdf")

        return try {
            var sheetCount = 0
            PDDocument.load(srcFile, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                    val layerUtil = LayerUtility(outDoc)
                    val total = srcDoc.numberOfPages
                    val sheetRect = if (perSheet == 2) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
                    val (cols, rows) = if (perSheet == 2) 2 to 1 else 2 to 2
                    val margin = 20f
                    val cellW = (sheetRect.width - margin * (cols + 1)) / cols
                    val cellH = (sheetRect.height - margin * (rows + 1)) / rows

                    var idx = 0
                    while (idx < total) {
                        context.checkCancelled()
                        val sheetPage = PDPage(sheetRect)
                        outDoc.addPage(sheetPage)
                        sheetCount++
                        PDPageContentStream(outDoc, sheetPage).use { cs ->
                            for (slot in 0 until perSheet) {
                                if (idx >= total) break
                                val form = layerUtil.importPageAsForm(srcDoc, idx)
                                val srcBox = srcDoc.getPage(idx).cropBox ?: srcDoc.getPage(idx).mediaBox
                                val scale = minOf(cellW / srcBox.width.coerceAtLeast(1f), cellH / srcBox.height.coerceAtLeast(1f))
                                val c = slot % cols
                                val r = slot / cols
                                val tx = margin + c * (cellW + margin) + (cellW - srcBox.width * scale) / 2f
                                val ty = sheetRect.height - margin - (r + 1) * cellH - r * margin + (cellH - srcBox.height * scale) / 2f
                                cs.saveGraphicsState()
                                cs.transform(Matrix(scale, 0f, 0f, scale, tx, ty))
                                cs.drawForm(form)
                                cs.restoreGraphicsState()
                                idx++
                            }
                        }
                    }
                    outDoc.save(outFile)
                }
            }
            val nupArtifact = GeneratedArtifact(
                suggestedFileName = "${single.file.displayName.substringBeforeLast('.')}_${perSheet}up.pdf",
                mimeType = "application/pdf",
                file = outFile,
                byteSize = outFile.length(),
            )
            ToolResult.Success(
                ToolOutput.FileResult(
                    artifacts = listOf(nupArtifact),
                    headline = "Imposed pages into $sheetCount ${perSheet}-up A4 handout sheet(s)",
                    details = listOf(MetricItem("Sheets", "$sheetCount"), MetricItem("Size", formatBytes(outFile.length()))),
                ),
            )
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            ToolResult.Failure("N-Up PDF imposition failed: ${e.message}", "PDF_NUP_ERR")
        }
    }
}

/** Renders Markdown or sanitized HTML/Text cleanly onto paginated A4 vector PDF pages offline. */
class MarkdownHtmlToPdfEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "html-markdown-to-pdf",
        title = "Markdown / HTML to PDF",
        subtitle = "Convert clean Markdown headings, bullets & code or sanitized text into A4 PDF",
        primaryCategory = ToolCategory.PDF,
        categories = persistentSetOf(ToolCategory.PDF, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.MARKDOWN, WrapKitFileType.TEXT, WrapKitFileType.XML),
        outputType = WrapKitFileType.PDF,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "Extract & Convert",
        acceptsFiles = true,
        supportsManualText = true,
        keywords = persistentListOf("markdown", "html", "pdf", "render", "document", "export"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult = when (input) {
        is ToolInput.SingleFile -> ValidationResult.Valid
        is ToolInput.Text -> if (input.text.isBlank()) ValidationResult.Invalid("Paste Markdown/text or pick a .md/.html file.") else ValidationResult.Valid
        else -> ValidationResult.Invalid("Provide Markdown or text.")
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val raw = when (input) {
            is ToolInput.SingleFile -> input.file.openBytes().decodeToString()
            is ToolInput.Text -> input.text
            else -> return ToolResult.Failure("No document input.", "MISSING_DOC")
        }
        val safeText = if (raw.contains("<html", true) || raw.contains("<body", true) || raw.contains("<p", true)) {
            MarkupSanitizer.sanitize(raw).sanitizedMarkup
                .replace(Regex("</?(p|div|br|h[1-6]|li|tr)[^>]*>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), "")
        } else {
            raw
        }

        val doc = PdfDocument()
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#14161A"); textSize = 11f }
        val h1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14161A"); textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#215A44"); textSize = 14f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val pageW = 595
        val pageH = 842
        val margin = 46f
        val maxW = pageW - margin * 2f
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        var y = margin + 12f

        for (rawLine in safeText.lines()) {
            context.checkCancelled()
            val trimmed = rawLine.trimEnd()
            val (paint, content, indent) = when {
                trimmed.startsWith("# ") -> Triple(h1Paint, trimmed.removePrefix("# ").trim(), 0f)
                trimmed.startsWith("## ") -> Triple(h2Paint, trimmed.removePrefix("## ").trim(), 0f)
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> Triple(bodyPaint, "• ${trimmed.drop(2).trim()}", 12f)
                else -> Triple(bodyPaint, trimmed, 0f)
            }
            val lineStep = paint.textSize * 1.45f
            if (content.isEmpty()) {
                y += lineStep * 0.65f
                continue
            }
            val wrapped = wrapLine(content, paint, maxW - indent)
            for (wLine in wrapped) {
                if (y > pageH - margin) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    canvas = page.canvas
                    y = margin + 12f
                }
                canvas.drawText(wLine, margin + indent, y, paint)
                y += lineStep
            }
        }
        doc.finishPage(page)

        val outFile = context.workspace.allocateTempFile("md_doc", ".pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()

        val name = (input as? ToolInput.SingleFile)?.file?.displayName?.substringBeforeLast('.') ?: "document"
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("${name}_export.pdf", "application/pdf", outFile, outFile.length())),
                headline = "Rendered $pageNum-page A4 PDF cleanly",
                details = listOf(MetricItem("Pages", "$pageNum"), MetricItem("Size", formatBytes(outFile.length()))),
            ),
        )
    }

    private fun wrapLine(text: String, paint: Paint, maxW: Float): List<String> {
        val words = text.split(' ')
        val out = mutableListOf<String>()
        var line = ""
        for (w in words) {
            val cand = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(cand) <= maxW) {
                line = cand
            } else {
                if (line.isNotEmpty()) out += line
                line = w
            }
        }
        if (line.isNotEmpty()) out += line
        return out
    }
}

// ------------------------- SECURITY (+2) -------------------------

/** Streaming file AES-256-GCM + PBKDF2-SHA256 (.wkitenc) encrypt/decrypt tool with FLAG_SECURE enforced. */
class FileAesEncryptorEngine : ToolEngine<ToolInput, ToolOutput.FileResult> {
    override val definition = ToolDefinition(
        id = "file-aes-encryptor",
        title = "File Vault AES-256-GCM",
        subtitle = "Encrypt or decrypt any local file via PBKDF2-SHA256 + AES-256-GCM (.wkitenc)",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.FILES),
        acceptedInputTypes = persistentSetOf(
            WrapKitFileType.BINARY, WrapKitFileType.PDF, WrapKitFileType.IMAGE,
            WrapKitFileType.ZIP, WrapKitFileType.TEXT, WrapKitFileType.CSV,
        ),
        outputType = WrapKitFileType.BINARY,
        archetype = WorkspaceArchetype.DOCUMENT_GRID,
        subGroup = "File Encryption",
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = false,
        keywords = persistentListOf("encrypt", "decrypt", "aes", "gcm", "pbkdf2", "password", "file"),
        options = persistentListOf(
            ToolOptionSpec.TextField("passphrase", "Encryption / Decryption Passphrase", defaultValue = "", placeholder = "Enter strong passphrase", isSensitive = true),
        ),
        safetyNote = "FLAG_SECURE is locked active. Uses PBKDF2-HMAC-SHA256 (210,000 iterations) + 12-byte GCM nonce.",
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        input as? ToolInput.SingleFile ?: return ValidationResult.Invalid("Select a file to encrypt or .wkitenc to decrypt.")
        val pass = input.options["passphrase"].orEmpty()
        if (pass.length < 4) return ValidationResult.Invalid("Open Options and enter a passphrase (at least 4 chars).")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.FileResult> {
        val single = input as? ToolInput.SingleFile ?: return ToolResult.Failure("Missing file.", "MISSING_FILE")
        val passChars = single.options["passphrase"].orEmpty().toCharArray()
        val srcFile = context.workspace.allocateTempFile("aes_in", ".bin")
        single.file.copyToFile(srcFile)

        val head = ByteArray(8)
        srcFile.inputStream().use { it.read(head) }
        val isDecrypt = head.contentEquals(MAGIC)
        val rng = SecureRandom()

        return try {
            if (isDecrypt) {
                decryptFile(srcFile, single.file.displayName, passChars, context)
            } else {
                encryptFile(srcFile, single.file.displayName, passChars, rng, context)
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            ToolResult.Failure(
                if (isDecrypt) "Decryption failed (wrong passphrase or corrupted .wkitenc)." else "Encryption failed: ${e.message}",
                "FILE_AES_ERROR",
            )
        } finally {
            passChars.fill('\u0000')
        }
    }

    private fun encryptFile(
        srcFile: File,
        origName: String,
        passChars: CharArray,
        rng: SecureRandom,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val key = deriveKey(passChars, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        val outFile = context.workspace.allocateTempFile("enc_out", ".wkitenc")
        val buf = ByteArray(16_384)
        FileOutputStream(outFile).buffered().use { rawFos ->
            rawFos.write(MAGIC)
            rawFos.write(salt)
            rawFos.write(iv)
            CipherOutputStream(rawFos, cipher).use { cos ->
                srcFile.inputStream().use { ins ->
                    while (true) {
                        context.checkCancelled()
                        val n = ins.read(buf)
                        if (n <= 0) break
                        cos.write(buf, 0, n)
                    }
                }
            }
        }
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact("${origName}.wkitenc", "application/octet-stream", outFile, outFile.length())),
                headline = "Encrypted '$origName' using PBKDF2-SHA256 + AES-256-GCM",
                details = listOf(MetricItem("Cipher", "AES-256-GCM"), MetricItem("Size", formatBytes(outFile.length()))),
            ),
        )
    }

    private fun decryptFile(
        srcFile: File,
        origName: String,
        passChars: CharArray,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.FileResult> {
        val salt = ByteArray(16)
        val iv = ByteArray(12)
        val outFile = context.workspace.allocateTempFile("dec_out", ".bin")
        val buf = ByteArray(16_384)
        srcFile.inputStream().buffered().use { ins ->
            val m = ByteArray(8)
            if (ins.read(m) != 8 || ins.read(salt) != 16 || ins.read(iv) != 12) {
                return ToolResult.Failure("Truncated .wkitenc header.", "AES_HEADER_ERR")
            }
            val key = deriveKey(passChars, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
            CipherInputStream(ins, cipher).use { cis ->
                FileOutputStream(outFile).buffered().use { fos ->
                    while (true) {
                        context.checkCancelled()
                        val n = cis.read(buf)
                        if (n <= 0) break
                        fos.write(buf, 0, n)
                    }
                }
            }
        }
        val cleanName = origName.removeSuffix(".wkitenc").ifEmpty { "decrypted_file" }
        return ToolResult.Success(
            ToolOutput.FileResult(
                artifacts = listOf(GeneratedArtifact(cleanName, "application/octet-stream", outFile, outFile.length())),
                headline = "Verified GCM tag & decrypted '$cleanName'",
                details = listOf(MetricItem("Status", "Authenticated"), MetricItem("Size", formatBytes(outFile.length()))),
            ),
        )
    }

    private fun deriveKey(pass: CharArray, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pass, salt, 210_000, 256)
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    private companion object {
        val MAGIC = "WKITENC1".toByteArray(Charsets.US_ASCII)
    }
}

/** Parses PEM / CRT / DER X.509 SSL/TLS certificates strictly offline to inspect Subject, SANs, validity & fingerprints. */
class PemCertInspectorEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "pem-cert-inspector",
        title = "X.509 SSL Certificate Inspector",
        subtitle = "Decode pasted .pem or local .crt/.cer certificates offline (Subject, SANs, SHA-256)",
        primaryCategory = ToolCategory.SECURITY,
        categories = persistentSetOf(ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.BINARY),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Keys & Auth",
        isSensitive = true,
        acceptsFiles = true,
        supportsManualText = true,
        keywords = persistentListOf("x509", "ssl", "tls", "pem", "crt", "certificate", "asn1"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult = when (input) {
        is ToolInput.SingleFile -> ValidationResult.Valid
        is ToolInput.Text -> if (input.text.isBlank()) ValidationResult.Invalid("Paste a PEM certificate or pick a .crt/.pem file.") else ValidationResult.Valid
        else -> ValidationResult.Invalid("Provide a certificate.")
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val bytes = when (input) {
            is ToolInput.SingleFile -> input.file.openBytes()
            is ToolInput.Text -> input.text.trim().encodeToByteArray()
            else -> return ToolResult.Failure("Missing certificate.", "MISSING_CERT")
        }
        val cert = try {
            CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as X509Certificate
        } catch (e: Exception) {
            return ToolResult.Failure("Unable to parse X.509 PEM/DER certificate: ${e.message}", "CERT_PARSE_ERR")
        }
        val der = cert.encoded
        val sha256 = MessageDigest.getInstance("SHA-256").digest(der).joinToString(":") { String.format(Locale.US, "%02X", it) }
        val sha1 = MessageDigest.getInstance("SHA-1").digest(der).joinToString(":") { String.format(Locale.US, "%02X", it) }
        val pubDesc = when (val pk = cert.publicKey) {
            is RSAPublicKey -> "RSA ${pk.modulus.bitLength()} bits"
            is ECPublicKey -> "EC ${pk.params.curve.field.fieldSize} bits"
            else -> pk.algorithm
        }
        val expired = System.currentTimeMillis() > cert.notAfter.time
        val notYet = System.currentTimeMillis() < cert.notBefore.time
        val sans = runCatching { cert.subjectAlternativeNames }.getOrNull()
            ?.mapNotNull { entry -> entry.getOrNull(1)?.toString() }
            ?.joinToString(", ")
            ?.ifEmpty { "(none)" }
            ?: "(none)"

        val entries = listOf(
            "Status" to when {
                expired -> "EXPIRED (past ${cert.notAfter})"
                notYet -> "NOT YET VALID (${cert.notBefore})"
                else -> "VALID WINDOW"
            },
            "Subject" to cert.subjectX500Principal.name,
            "Issuer" to cert.issuerX500Principal.name,
            "Serial (Hex)" to cert.serialNumber.toString(16).uppercase(Locale.US),
            "Valid From" to "${cert.notBefore}",
            "Valid Until" to "${cert.notAfter}",
            "Public Key" to pubDesc,
            "Sig Algorithm" to cert.sigAlgName,
            "Subject Alt Names" to sans,
            "SHA-256 Fingerprint" to sha256,
            "SHA-1 Fingerprint" to sha1,
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "X.509 CERTIFICATE INSPECTOR",
                sections = listOf(InspectorSection("CERTIFICATE FIELDS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}
