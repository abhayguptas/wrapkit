package dev.wrapkit.engines.pure.data

import dev.wrapkit.core.model.ChoiceItem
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
import dev.wrapkit.engines.pure.extractOptions
import dev.wrapkit.engines.pure.extractTextPayload
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import java.util.Locale
import kotlin.math.sqrt

/** Computes Union, Intersection, Difference, or Symmetric Diff over two pasted line lists. */
class ListSetOpsEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "list-set-ops",
        title = "List Set Operations (A ∩ B)",
        subtitle = "Compute Union, Intersection, A-B, B-A, and Symmetric Diff between two lists",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.CSV),
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        subGroup = "Tables & Sets",
        relatedToolIds = persistentListOf("sort-dedup-lines", "text-diff"),
        keywords = persistentListOf("union", "intersection", "diff", "set", "compare", "lists"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "op",
                label = "Set Operation",
                defaultKey = "intersect",
                choices = listOf(
                    ChoiceItem("intersect", "Intersection (A ∩ B)"),
                    ChoiceItem("union", "Union (A ∪ B)"),
                    ChoiceItem("a_minus_b", "Only in A (A - B)"),
                    ChoiceItem("b_minus_a", "Only in B (B - A)"),
                    ChoiceItem("sym_diff", "Symmetric Diff (A Δ B)"),
                ),
            ),
            ToolOptionSpec.Toggle("ignore_case", "Ignore case", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val t = input as? ToolInput.Text ?: return ValidationResult.Invalid("Paste List A and List B to compare.")
        if (t.text.isBlank() && t.secondaryText.isBlank()) return ValidationResult.Invalid("Provide items in List A and/or List B.")
        return ValidationResult.Valid
    }

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val t = input as? ToolInput.Text ?: return ToolResult.Failure("Dual list input expected.", "INVALID_INPUT")
        val op = t.options["op"] ?: "intersect"
        val ignoreCase = t.options["ignore_case"]?.toBooleanStrictOrNull() ?: false
        val listA = t.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val listB = t.secondaryText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        fun keyOf(s: String) = if (ignoreCase) s.lowercase(Locale.US) else s
        val mapA = linkedMapOf<String, String>().apply { listA.forEach { putIfAbsent(keyOf(it), it) } }
        val mapB = linkedMapOf<String, String>().apply { listB.forEach { putIfAbsent(keyOf(it), it) } }

        val out = when (op) {
            "union" -> (mapA.entries + mapB.entries).distinctBy { it.key }.map { it.value }
            "a_minus_b" -> mapA.filterKeys { it !in mapB }.values.toList()
            "b_minus_a" -> mapB.filterKeys { it !in mapA }.values.toList()
            "sym_diff" -> mapA.filterKeys { it !in mapB }.values + mapB.filterKeys { it !in mapA }.values
            else -> mapA.filterKeys { it in mapB }.values.toList()
        }
        return successText(
            text = out.joinToString("\n"),
            format = op.uppercase(Locale.US),
            metrics = listOf(MetricItem("|A|", "${mapA.size}"), MetricItem("|B|", "${mapB.size}"), MetricItem("Out", "${out.size}")),
        )
    }
}

/** Converts GitHub-Flavored Markdown pipe tables <-> CSV cleanly. */
class MarkdownTableCsvEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "markdown-table-csv",
        title = "Markdown Table <-> CSV",
        subtitle = "Convert GFM Markdown pipe tables cleanly to/from CSV or TSV",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.MARKDOWN, WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Tables & Sets",
        relatedToolIds = persistentListOf("csv-viewer", "sql-insert-from-csv"),
        keywords = persistentListOf("markdown", "table", "csv", "gfm", "pipe"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "direction",
                label = "Direction",
                defaultKey = "csv_to_md",
                choices = listOf(
                    ChoiceItem("csv_to_md", "CSV → Markdown Table"),
                    ChoiceItem("md_to_csv", "Markdown Table → CSV"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val dir = extractOptions(input)["direction"] ?: "csv_to_md"
        if (dir == "md_to_csv") {
            val rows = raw.lines()
                .map { it.trim() }
                .filter { it.startsWith("|") && !it.matches(Regex("^\\|[\\s:\\-|]+\\|$")) }
                .map { line ->
                    line.trim('|').split('|').map { it.trim() }
                }
            if (rows.isEmpty()) return ToolResult.Failure("No valid Markdown pipe rows found.", "MD_TABLE_ERROR")
            return successText(CsvCodec.format(rows, ','), format = "CSV", metrics = listOf(MetricItem("Rows", "${rows.size}")))
        }
        val parsed = CsvCodec.parse(raw, ',')
        if (parsed.headers.isEmpty()) return ToolResult.Failure("Empty CSV table.", "CSV_EMPTY")
        val allRows = listOf(parsed.headers) + parsed.rows
        val colCount = parsed.headers.size
        val md = buildString {
            append("| ").append(allRows.first().joinToString(" | ")).appendLine(" |")
            append("| ").append(List(colCount) { "---" }.joinToString(" | ")).appendLine(" |")
            allRows.drop(1).forEach { row ->
                append("| ").append(List(colCount) { idx -> row.getOrElse(idx) { "" } }.joinToString(" | ")).appendLine(" |")
            }
        }.trim()
        return successText(md, format = "MARKDOWN", metrics = listOf(MetricItem("Rows", "${allRows.size}")), markdown = false)
    }
}

/** Generates multi-row ANSI SQL INSERT statements from CSV rows with safe SQL literal escaping. */
class SqlInsertFromCsvEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "sql-insert-from-csv",
        title = "CSV to SQL INSERTs",
        subtitle = "Convert CSV headers & rows into clean parameterized SQL INSERT INTO statements",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Tables & Sets",
        relatedToolIds = persistentListOf("sql-formatter", "csv-viewer"),
        keywords = persistentListOf("sql", "insert", "csv", "database", "seed"),
        options = persistentListOf(
            ToolOptionSpec.TextField("table_name", "SQL Table Name", defaultValue = "records", placeholder = "records"),
            ToolOptionSpec.Toggle("infer_numbers", "Unquote numeric & boolean literals", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val opts = extractOptions(input)
        val rawTable = opts["table_name"].orEmpty().trim().ifEmpty { "records" }
        val safeTable = rawTable.replace(Regex("[^A-Za-z0-9_.]"), "_").ifEmpty { "records" }
        val inferNums = opts["infer_numbers"]?.toBooleanStrictOrNull() ?: true
        val parsed = CsvCodec.parse(raw, ',')
        if (parsed.headers.isEmpty() || parsed.rows.isEmpty()) {
            return ToolResult.Failure("Provide a CSV header row plus at least one data row.", "CSV_NEEDS_ROWS")
        }
        val headers = parsed.headers.map { col -> col.trim().replace(Regex("[^A-Za-z0-9_]"), "_").ifEmpty { "col" } }
        val valuesSql = parsed.rows.map { row ->
            context.checkCancelled()
            val vals = headers.indices.map { i ->
                val v = row.getOrElse(i) { "" }.trim()
                when {
                    v.isEmpty() || v.equals("null", true) -> "NULL"
                    inferNums && (v.equals("true", true) || v.equals("false", true)) -> v.uppercase(Locale.US)
                    inferNums && v.matches(Regex("^-?\\d+(?:\\.\\d+)?$")) -> v
                    else -> "'${v.replace("'", "''")}'"
                }
            }
            "(${vals.joinToString(", ")})"
        }
        val sql = "INSERT INTO $safeTable (${headers.joinToString(", ")})\nVALUES\n  ${valuesSql.joinToString(",\n  ")};"
        return successText(sql, format = "SQL", metrics = listOf(MetricItem("Rows", "${valuesSql.size}"), MetricItem("Cols", "${headers.size}")))
    }
}

/** Profiles value frequency counts and draws an ASCII bar histogram for any CSV column. */
class CsvFrequencyHistogramEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "csv-frequency-histogram",
        title = "CSV Column Histogram",
        subtitle = "Compute value frequency distribution, top values, and bar breakdown for a column",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.CSV, WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Analytics",
        relatedToolIds = persistentListOf("csv-viewer", "stats-calculator"),
        keywords = persistentListOf("frequency", "histogram", "distribution", "csv", "count"),
        options = persistentListOf(
            ToolOptionSpec.IntSlider("col_index", "Column Index (0-based)", min = 0, max = 20, defaultValue = 0),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val colIdx = extractOptions(input)["col_index"]?.toIntOrNull() ?: 0
        val parsed = CsvCodec.parse(raw, ',')
        if (parsed.headers.isEmpty() || parsed.rows.isEmpty()) return ToolResult.Failure("CSV needs header + rows.", "CSV_EMPTY")
        val colName = parsed.headers.getOrElse(colIdx) { "col_$colIdx" }
        val counts = linkedMapOf<String, Int>()
        val dataRows = parsed.rows
        dataRows.forEach { row ->
            val v = row.getOrElse(colIdx) { "" }.trim().ifEmpty { "(blank)" }
            counts[v] = (counts[v] ?: 0) + 1
        }
        val sorted = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        val maxCount = sorted.firstOrNull()?.value?.coerceAtLeast(1) ?: 1
        val report = buildString {
            appendLine("Column #$colIdx: $colName (${dataRows.size} rows, ${sorted.size} unique)")
            appendLine()
            sorted.take(25).forEach { (k, c) ->
                val pct = (c * 100.0) / dataRows.size.coerceAtLeast(1)
                val barLen = ((c.toDouble() / maxCount) * 16).toInt().coerceAtLeast(1)
                val bar = "#".repeat(barLen)
                appendLine(String.format(Locale.US, "%-20s %6d (%5.1f%%)  %s", k.take(20), c, pct, bar))
            }
        }.trim()
        return successText(report, format = "HISTOGRAM", metrics = listOf(MetricItem("Rows", "${dataRows.size}"), MetricItem("Unique", "${sorted.size}")))
    }
}

/** Computes OLS linear regression (slope, intercept, R-squared, RMSE) on x,y pairs. */
class LinearRegressionEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "unit-vector-matrix",
        title = "Linear Regression (OLS & R²)",
        subtitle = "Fit y = mx + b, Pearson r, R², and RMSE from 'x, y' pairs or sequential series",
        primaryCategory = ToolCategory.DATA,
        categories = persistentSetOf(ToolCategory.DATA, ToolCategory.BUSINESS),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.CSV),
        archetype = WorkspaceArchetype.CALCULATOR_DOCUMENT,
        subGroup = "Analytics",
        relatedToolIds = persistentListOf("stats-calculator"),
        keywords = persistentListOf("regression", "slope", "r2", "correlation", "pearson", "trend"),
        options = persistentListOf(
            ToolOptionSpec.TextField("predict_x", "Predict Y at X =", defaultValue = "", placeholder = "e.g. 12"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val raw = extractTextPayload(input, context).trim()
        val points = mutableListOf<Pair<Double, Double>>()
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        lines.forEachIndexed { idx, line ->
            val parts = line.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                val x = parts[0].toDoubleOrNull()
                val y = parts[1].toDoubleOrNull()
                if (x != null && y != null) points += x to y
            } else if (parts.size == 1) {
                parts[0].toDoubleOrNull()?.let { y -> points += (idx + 1).toDouble() to y }
            }
        }
        if (points.size < 2) {
            return ToolResult.Failure("Enter at least 2 numeric rows ('x, y' pairs or y values).", "REGRESSION_MIN_POINTS")
        }
        val n = points.size.toDouble()
        val meanX = points.sumOf { it.first } / n
        val meanY = points.sumOf { it.second } / n
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        for ((x, y) in points) {
            val dx = x - meanX
            val dy = y - meanY
            sxx += dx * dx
            syy += dy * dy
            sxy += dx * dy
        }
        if (sxx == 0.0) return ToolResult.Failure("All X values are identical; slope undefined.", "ZERO_VARIANCE_X")
        val slope = sxy / sxx
        val intercept = meanY - slope * meanX
        val r = if (syy > 0.0) sxy / sqrt(sxx * syy) else 1.0
        val r2 = r * r
        val sse = points.sumOf { (x, y) -> val err = y - (slope * x + intercept); err * err }
        val rmse = sqrt(sse / n)
        val entries = mutableListOf(
            "Points (N)" to "${points.size}",
            "Equation" to String.format(Locale.US, "y = %.4fx %s %.4f", slope, if (intercept >= 0) "+" else "-", kotlin.math.abs(intercept)),
            "Slope (m)" to String.format(Locale.US, "%.6f", slope),
            "Intercept (b)" to String.format(Locale.US, "%.6f", intercept),
            "Pearson r" to String.format(Locale.US, "%.6f", r),
            "R² (Fit)" to String.format(Locale.US, "%.6f", r2),
            "RMSE" to String.format(Locale.US, "%.6f", rmse),
        )
        extractOptions(input)["predict_x"]?.trim()?.toDoubleOrNull()?.let { px ->
            entries += "Predicted y($px)" to String.format(Locale.US, "%.4f", slope * px + intercept)
        }
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "LINEAR REGRESSION (OLS)",
                sections = listOf(InspectorSection("MODEL COEFFICIENTS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }
}
