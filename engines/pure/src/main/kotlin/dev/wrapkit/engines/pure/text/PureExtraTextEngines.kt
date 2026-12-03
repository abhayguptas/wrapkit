package dev.wrapkit.engines.pure.text

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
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
import dev.wrapkit.engines.pure.successText
import dev.wrapkit.engines.pure.validateTextInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlin.math.min

/**
 * Computes bounded line-by-line LCS diff between Input A and Input B without allocations blowing up.
 */
class TextDiffEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "text-diff",
        title = "Text Diff Checker",
        subtitle = "Compare two text blocks line by line with additions and deletions",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        relatedToolIds = persistentListOf("json-diff", "text-cleaner", "find-replace"),
        keywords = persistentListOf("diff", "compare", "text", "patch", "lines"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("ignore_case", "Ignore case differences", defaultValue = false),
            ToolOptionSpec.Toggle("trim_lines", "Trim line whitespace", defaultValue = false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val t = input as? ToolInput.Text
            ?: return ValidationResult.Invalid("Enter Input A and Input B text blocks to compare.")
        if (t.text.isEmpty() && t.secondaryText.isEmpty()) {
            return ValidationResult.Invalid("Enter text in Input A or Input B to compare.")
        }
        if (t.text.length + t.secondaryText.length > policy.maxTextChars) {
            return ValidationResult.Invalid("Combined inputs exceed ${policy.maxTextChars} characters.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val textInput = input as? ToolInput.Text
            ?: return ToolResult.Failure("Expected two text blocks.", "INVALID_INPUT")
        val opts = extractOptions(input)
        val ignoreCase = opts["ignore_case"]?.toBooleanStrictOrNull() ?: false
        val trimLines = opts["trim_lines"]?.toBooleanStrictOrNull() ?: false

        val linesA = textInput.text.lines().take(2_500)
        val linesB = textInput.secondaryText.lines().take(2_500)

        fun norm(line: String): String {
            val t = if (trimLines) line.trim() else line
            return if (ignoreCase) t.lowercase() else t
        }

        val m = linesA.size
        val n = linesB.size
        // Guard O(m*n) memory: if m*n > 1_000_000 fall back to fast line-indexed diff
        val outputLines = mutableListOf<String>()
        var added = 0
        var removed = 0
        var unchanged = 0

        if (m.toLong() * n.toLong() <= 800_000L) {
            val dp = Array(m + 1) { IntArray(n + 1) }
            for (i in m - 1 downTo 0) {
                context.checkCancelled()
                for (j in n - 1 downTo 0) {
                    dp[i][j] = if (norm(linesA[i]) == norm(linesB[j])) {
                        1 + dp[i + 1][j + 1]
                    } else {
                        maxOf(dp[i + 1][j], dp[i][j + 1])
                    }
                }
            }
            var i = 0
            var j = 0
            while (i < m || j < n) {
                if (i < m && j < n && norm(linesA[i]) == norm(linesB[j])) {
                    outputLines += "  ${linesA[i]}"
                    unchanged++
                    i++
                    j++
                } else if (j < n && (i == m || dp[i][j + 1] >= dp[i + 1][j])) {
                    outputLines += "+ ${linesB[j]}"
                    added++
                    j++
                } else {
                    outputLines += "- ${linesA[i]}"
                    removed++
                    i++
                }
            }
        } else {
            val maxLen = maxOf(m, n)
            for (idx in 0 until maxLen) {
                context.checkCancelled()
                val a = linesA.getOrNull(idx)
                val b = linesB.getOrNull(idx)
                when {
                    a != null && b != null && norm(a) == norm(b) -> {
                        outputLines += "  $a"
                        unchanged++
                    }
                    a != null && b != null -> {
                        outputLines += "- $a"
                        outputLines += "+ $b"
                        removed++
                        added++
                    }
                    a != null -> {
                        outputLines += "- $a"
                        removed++
                    }
                    b != null -> {
                        outputLines += "+ $b"
                        added++
                    }
                }
            }
        }

        return successText(
            text = if (added == 0 && removed == 0) "No differences found ($unchanged identical lines)." else outputLines.joinToString("\n"),
            format = "DIFF",
            metrics = listOf(
                MetricItem("Added", "+$added"),
                MetricItem("Removed", "-$removed"),
                MetricItem("Unchanged", "$unchanged"),
            ),
        )
    }
}

/**
 * Linear-time RE2/J-backed Find & Replace engine for text transformations.
 */
class FindAndReplaceEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "find-replace",
        title = "Find & Replace (RE2/J)",
        subtitle = "Linear-time ReDoS-safe regex or literal text replacement",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        outputType = WrapKitFileType.TEXT,
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("regex-tester", "text-cleaner", "text-diff"),
        keywords = persistentListOf("find", "replace", "regex", "substitute", "text"),
        safetyNote = "Powered by Google RE2/J for guaranteed linear-time execution without backtracking.",
        options = persistentListOf(
            ToolOptionSpec.TextField("find_pattern", "Find Pattern", defaultValue = "", placeholder = "word or RE2 regex"),
            ToolOptionSpec.TextField("replace_with", "Replace With", defaultValue = "", placeholder = "replacement ($1 supported)"),
            ToolOptionSpec.Toggle("use_regex", "Regex mode (RE2/J)", defaultValue = true),
            ToolOptionSpec.Toggle("ignore_case", "Case-insensitive", defaultValue = false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val base = validateTextInput(input, policy)
        if (base is ValidationResult.Invalid) return base
        val pattern = extractOptions(input)["find_pattern"].orEmpty()
        if (pattern.isEmpty()) return ValidationResult.Invalid("Enter a search pattern in Options → Find Pattern.")
        if (pattern.length > 2_000) return ValidationResult.Invalid("Search pattern exceeds 2,000 characters.")
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = dev.wrapkit.engines.pure.extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)
        val findPattern = opts["find_pattern"].orEmpty()
        val replacement = opts["replace_with"].orEmpty()
        val useRegex = opts["use_regex"]?.toBooleanStrictOrNull() ?: true
        val ignoreCase = opts["ignore_case"]?.toBooleanStrictOrNull() ?: false

        val quotedOrPattern = if (useRegex) findPattern else Pattern.quote(findPattern)
        val flags = if (ignoreCase) Pattern.CASE_INSENSITIVE else 0
        val compiled = try {
            Pattern.compile(quotedOrPattern, flags)
        } catch (e: PatternSyntaxException) {
            return ToolResult.Failure("RE2 syntax error: ${e.description}", "REGEX_SYNTAX_ERROR")
        }

        val matcher = compiled.matcher(raw)
        var count = 0
        val sb = StringBuffer()
        while (matcher.find()) {
            context.checkCancelled()
            count++
            try {
                matcher.appendReplacement(sb, replacement)
            } catch (e: Exception) {
                return ToolResult.Failure("Replacement error: ${e.message}", "REPLACEMENT_ERROR")
            }
            if (count >= 100_000) break
        }
        matcher.appendTail(sb)

        return successText(
            text = sb.toString(),
            format = "REPLACED",
            metrics = listOf(
                MetricItem("Replacements", "$count"),
                MetricItem("Mode", if (useRegex) "RE2/J Regex" else "Literal"),
            ),
        )
    }
}
