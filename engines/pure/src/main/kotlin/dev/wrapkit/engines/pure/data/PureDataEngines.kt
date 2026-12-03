package dev.wrapkit.engines.pure.data

import dev.wrapkit.core.model.ChoiceItem
import dev.wrapkit.core.model.ColumnProfile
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
import dev.wrapkit.engines.pure.PureJsonFormats
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.sqrt

internal object CsvCodec {
    fun parse(text: String, delimiter: Char, maxPreviewRows: Int = 5_000): ParsedCsv {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        var totalRows = 0

        fun finishCell() {
            currentRow += cell.toString()
            cell.clear()
        }

        fun finishRow() {
            if (currentRow.isNotEmpty() || cell.isNotEmpty()) {
                finishCell()
                totalRows++
                if (rows.size < maxPreviewRows) {
                    rows += currentRow.toList()
                }
                currentRow.clear()
            }
        }

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> finishCell()
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') i++
                        finishRow()
                    }
                    '\n' -> finishRow()
                    else -> cell.append(ch)
                }
            }
            i++
        }
        finishRow()
        if (rows.isEmpty()) return ParsedCsv(emptyList(), emptyList(), 0)
        val headers = rows.first()
        val dataRows = rows.drop(1).map { row ->
            if (row.size < headers.size) {
                row + List(headers.size - row.size) { "" }
            } else {
                row.take(headers.size)
            }
        }
        return ParsedCsv(headers, dataRows, (totalRows - 1).coerceAtLeast(0))
    }

    fun detectDelimiter(sample: String): Char {
        val firstLine = sample.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        val candidates = listOf(',', ';', '\t', '|')
        return candidates.maxByOrNull { delim -> firstLine.count { it == delim } }
            ?.takeIf { delim -> firstLine.count { it == delim } > 0 }
            ?: ','
    }

    fun formatCell(value: String, delimiter: Char): String {
        val needsQuote = value.contains(delimiter) || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    fun format(rows: List<List<String>>, delimiter: Char): String =
        rows.joinToString("\n") { row -> row.joinToString(delimiter.toString()) { formatCell(it, delimiter) } }

    data class ParsedCsv(
        val headers: List<String>,
        val rows: List<List<String>>,
        val totalRowsCount: Int,
    )
}

class CsvViewerEngine : ToolEngine<ToolInput, ToolOutput.TableResult> {
    override val definition = ToolDefinition(
        id = "csv-viewer",
        title = "CSV Studio & Viewer",
        subtitle = "Explore virtualized tables, sort columns, and profile column types",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.FILES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.CSV,
        archetype = WorkspaceArchetype.CUSTOM_CSV_STUDIO,
        isFeatured = true,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("csv-cleaner", "json-formatter"),
        keywords = persistentListOf("csv", "tsv", "spreadsheet", "table", "profile"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "delimiter",
                label = "Delimiter",
                defaultKey = "auto",
                choices = listOf(
                    ChoiceItem("auto", "Auto-detect"),
                    ChoiceItem(",", "Comma (,)"),
                    ChoiceItem(";", "Semicolon (;)"),
                    ChoiceItem("\t", "Tab (TSV)"),
                    ChoiceItem("|", "Pipe (|)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TableResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val delimOpt = extractOptions(input)["delimiter"] ?: "auto"
        val delim = if (delimOpt == "auto") CsvCodec.detectDelimiter(raw) else delimOpt.firstOrNull() ?: ','
        val parsed = CsvCodec.parse(raw, delim)
        if (parsed.headers.isEmpty()) {
            return ToolResult.Failure("No CSV headers or rows found.", "CSV_EMPTY")
        }

        val profiles = parsed.headers.mapIndexed { colIdx, name ->
            context.checkCancelled()
            val values = parsed.rows.map { it.getOrElse(colIdx) { "" }.trim() }
            val nonEmpty = values.filter { it.isNotEmpty() }
            val inferred = inferType(nonEmpty)
            ColumnProfile(
                name = name.ifBlank { "Column ${colIdx + 1}" },
                nonEmptyCount = nonEmpty.size,
                uniqueCount = nonEmpty.toSet().size,
                inferredType = inferred,
            )
        }

        return ToolResult.Success(
            ToolOutput.TableResult(
                headers = parsed.headers,
                rows = parsed.rows,
                totalRowsBeforeCap = parsed.totalRowsCount,
                columnProfiles = profiles,
            ),
        )
    }

    private fun inferType(samples: List<String>): String {
        if (samples.isEmpty()) return "Empty"
        if (samples.all { it.toLongOrNull() != null }) return "Integer"
        if (samples.all { it.toBigDecimalOrNull() != null }) return "Decimal"
        if (samples.all { it.equals("true", true) || it.equals("false", true) }) return "Boolean"
        return "Text"
    }
}

class CsvCleanerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "csv-cleaner",
        title = "CSV Cleaner & Normalizer",
        subtitle = "Trim cells, remove duplicate/blank rows, and normalize quoting",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.CSV,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("csv-viewer", "text-cleaner"),
        keywords = persistentListOf("csv", "clean", "dedupe", "trim", "normalize"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("trimCells", "Trim whitespace in cells", true),
            ToolOptionSpec.Toggle("dedupeRows", "Remove exact duplicate rows", true),
            ToolOptionSpec.Toggle("dropBlankRows", "Drop all-empty rows", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val delim = CsvCodec.detectDelimiter(raw)
        val parsed = CsvCodec.parse(raw, delim, maxPreviewRows = 100_000)
        if (parsed.headers.isEmpty()) {
            return ToolResult.Failure("No CSV rows found to clean.", "CSV_EMPTY")
        }

        val trimCells = opts["trimCells"] != "false"
        val dedupeRows = opts["dedupeRows"] != "false"
        val dropBlankRows = opts["dropBlankRows"] != "false"

        val cleanHeaders = if (trimCells) parsed.headers.map { it.trim() } else parsed.headers
        var rows = parsed.rows.map { row ->
            if (trimCells) row.map { it.trim() } else row
        }
        val initialCount = rows.size
        if (dropBlankRows) {
            rows = rows.filter { row -> row.any { it.isNotEmpty() } }
        }
        if (dedupeRows) {
            rows = rows.distinct()
        }

        val outputCsv = buildString {
            appendLine(cleanHeaders.joinToString(",") { CsvCodec.formatCell(it, ',') })
            rows.forEach { row ->
                appendLine(row.joinToString(",") { CsvCodec.formatCell(it, ',') })
            }
        }.trimEnd()

        return successText(
            text = outputCsv,
            format = "CSV",
            metrics = listOf(
                MetricItem("Before", "$initialCount rows"),
                MetricItem("After", "${rows.size} rows"),
                MetricItem("Columns", cleanHeaders.size.toString()),
            ),
        )
    }
}

/**
 * Flattens JSON object arrays into CSV and renders directly inside CsvDataStudio.
 */
class JsonToCsvEngine : ToolEngine<ToolInput, ToolOutput.TableResult> {
    override val definition = ToolDefinition(
        id = "json-to-csv",
        title = "JSON to CSV Table",
        subtitle = "Convert a JSON array of objects into RFC-4180 CSV & open in CSV Studio",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.JSON, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.CSV,
        archetype = WorkspaceArchetype.CUSTOM_CSV_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("csv-to-json", "csv-viewer", "json-formatter"),
        keywords = persistentListOf("json", "csv", "flatten", "table", "export"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TableResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val elem = try {
            Json.parseToJsonElement(raw)
        } catch (e: Exception) {
            return ToolResult.Failure("Invalid JSON: ${e.message}", "JSON_PARSE_ERROR")
        }
        val items = when (elem) {
            is JsonArray -> elem.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(elem)
            else -> emptyList()
        }
        if (items.isEmpty()) {
            return ToolResult.Failure("Expected a JSON object or non-empty array of JSON objects.", "JSON_SHAPE_ERROR")
        }
        val headers = linkedSetOf<String>()
        items.take(5_000).forEach { obj -> headers += obj.keys }
        val headerList = headers.toList()
        val rows = items.take(5_000).map { obj ->
            context.checkCancelled()
            headerList.map { k ->
                when (val v = obj[k]) {
                    null, is JsonNull -> ""
                    is JsonPrimitive -> v.content
                    else -> v.toString()
                }
            }
        }
        val csvText = buildString {
            appendLine(headerList.joinToString(",") { CsvCodec.formatCell(it, ',') })
            rows.forEach { r -> appendLine(r.joinToString(",") { CsvCodec.formatCell(it, ',') }) }
        }.trimEnd()

        val profiles = headerList.mapIndexed { idx, name ->
            val col = rows.map { it[idx] }.filter { it.isNotEmpty() }
            ColumnProfile(name, col.size, col.toSet().size, "Value")
        }
        return ToolResult.Success(
            ToolOutput.TableResult(
                headers = headerList,
                rows = rows,
                totalRowsBeforeCap = items.size,
                columnProfiles = profiles,
                exportedCsvText = csvText,
            ),
        )
    }
}

/**
 * Converts CSV/TSV datasets into formatted JSON arrays with optional primitive type inference.
 */
class CsvToJsonEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "csv-to-json",
        title = "CSV to JSON Converter",
        subtitle = "Convert CSV or TSV rows into structured JSON object arrays locally",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.JSON,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("json-to-csv", "csv-viewer", "json-formatter"),
        keywords = persistentListOf("csv", "tsv", "json", "convert", "array"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("infer_types", "Infer numbers & booleans", defaultValue = true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val infer = extractOptions(input)["infer_types"]?.toBooleanStrictOrNull() ?: true
        val delim = CsvCodec.detectDelimiter(raw)
        val parsed = CsvCodec.parse(raw, delim, maxPreviewRows = 50_000)
        if (parsed.headers.isEmpty()) {
            return ToolResult.Failure("No CSV headers or rows found.", "CSV_EMPTY")
        }

        val objects = parsed.rows.map { row ->
            context.checkCancelled()
            val map = linkedMapOf<String, JsonElement>()
            parsed.headers.forEachIndexed { idx, header ->
                val rawVal = row.getOrElse(idx) { "" }
                val key = header.ifBlank { "col_${idx + 1}" }
                map[key] = if (!infer) {
                    JsonPrimitive(rawVal)
                } else {
                    when {
                        rawVal.isEmpty() -> JsonNull
                        rawVal.equals("true", true) || rawVal.equals("false", true) -> JsonPrimitive(rawVal.toBoolean())
                        rawVal.toLongOrNull() != null -> JsonPrimitive(rawVal.toLong())
                        rawVal.toDoubleOrNull() != null -> JsonPrimitive(rawVal.toDouble())
                        else -> JsonPrimitive(rawVal)
                    }
                }
            }
            JsonObject(map)
        }
        val encoded = PureJsonFormats.PRETTY_2
            .encodeToString(JsonArray.serializer(), JsonArray(objects))
        return successText(
            text = encoded,
            format = "JSON",
            metrics = listOf(
                MetricItem("Records", "${objects.size}"),
                MetricItem("Fields", "${parsed.headers.size}"),
            ),
        )
    }
}

/**
 * Descriptive statistics & quartiles calculator for numeric series or CSV columns.
 */
class DataStatsEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "stats-calculator",
        title = "Statistics & Quartiles",
        subtitle = "Mean, median, mode, min/max, quartiles, and std dev over datasets",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.BUSINESS, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("csv-viewer", "percentage-calculator"),
        keywords = persistentListOf("stats", "statistics", "mean", "median", "stddev", "variance", "quartiles"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val nums = Regex("""[-+]?\d+(?:\.\d+)?""")
            .findAll(raw)
            .take(100_000)
            .mapNotNull { it.value.toBigDecimalOrNull() }
            .toList()
        if (nums.isEmpty()) {
            return ToolResult.Failure("No numeric values found in input.", "NO_NUMERIC_DATA")
        }

        val sorted = nums.sorted()
        val n = sorted.size
        val nBd = BigDecimal(n)
        val sum = sorted.fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }
        val mean = sum.divide(nBd, MathContext.DECIMAL128)
        val minV = sorted.first()
        val maxV = sorted.last()
        val range = maxV.subtract(minV)

        fun medianOf(slice: List<BigDecimal>): BigDecimal {
            val m = slice.size
            return if (m % 2 == 1) slice[m / 2]
            else slice[m / 2 - 1].add(slice[m / 2]).divide(BigDecimal("2"), MathContext.DECIMAL128)
        }

        val median = medianOf(sorted)
        val q1 = if (n >= 2) medianOf(sorted.subList(0, n / 2)) else sorted.first()
        val q3 = if (n >= 2) medianOf(sorted.subList((n + 1) / 2, n)) else sorted.last()

        val freq = sorted.groupingBy { it.stripTrailingZeros() }.eachCount()
        val maxFreq = freq.values.maxOrNull() ?: 1
        val modes = if (maxFreq <= 1) "None (all unique)" else freq.filterValues { it == maxFreq }.keys.take(5).joinToString(", ") { it.toPlainString() } + " (x$maxFreq)"

        var sqDiffSum = 0.0
        val meanD = mean.toDouble()
        for (v in sorted) {
            val d = v.toDouble() - meanD
            sqDiffSum += d * d
        }
        val popStdDev = sqrt(sqDiffSum / n)
        val sampleStdDev = if (n > 1) sqrt(sqDiffSum / (n - 1)) else 0.0

        val iqr = q3.subtract(q1).stripTrailingZeros().toPlainString()
        val entries = listOf(
            "Count" to "$n",
            "Sum" to sum.stripTrailingZeros().toPlainString(),
            "Mean (Avg)" to mean.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),
            "Median (Q2)" to median.stripTrailingZeros().toPlainString(),
            "Mode(s)" to modes,
            "Min / Max" to "${minV.stripTrailingZeros().toPlainString()}  /  ${maxV.stripTrailingZeros().toPlainString()}",
            "Range" to range.stripTrailingZeros().toPlainString(),
            "Q1 / Q3 / IQR" to "${q1.stripTrailingZeros().toPlainString()} / ${q3.stripTrailingZeros().toPlainString()} / $iqr",
            "Sample StdDev" to String.format(java.util.Locale.US, "%.4f", sampleStdDev),
            "Population StdDev" to String.format(java.util.Locale.US, "%.4f", popStdDev),
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "DESCRIPTIVE STATISTICS",
                sections = listOf(dev.wrapkit.core.model.InspectorSection("SUMMARY METRICS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}
