package dev.wrapkit.core.security

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Linear-time O(n*m) regular expression executor backed by Google RE2/J to neutralize ReDoS
 * catastrophic backtracking attacks.
 */
object LinearRegexEngine {

    const val MAX_PATTERN_LENGTH = 10_000
    const val MAX_INPUT_LENGTH = 1_000_000
    const val MAX_MATCHES = 5_000

    data class MatchSpan(
        val start: Int,
        val end: Int,
        val fullMatch: String,
        val groups: List<String?>,
    )

    sealed interface RegexExecutionResult {
        data class Success(
            val matches: List<MatchSpan>,
            val truncated: Boolean,
            val replacedText: String?,
            val elapsedMillis: Long,
        ) : RegexExecutionResult

        data class Error(
            val message: String,
            val unsupportedFeatureHint: String? = null,
        ) : RegexExecutionResult
    }

    suspend fun evaluate(
        patternText: String,
        inputText: String,
        replacement: String? = null,
        caseInsensitive: Boolean = false,
        multiline: Boolean = false,
        dotAll: Boolean = false,
    ): RegexExecutionResult = withContext(Dispatchers.Default) {
        if (patternText.isEmpty()) {
            return@withContext RegexExecutionResult.Error("Enter a regex pattern to match.")
        }
        if (patternText.length > MAX_PATTERN_LENGTH) {
            return@withContext RegexExecutionResult.Error(
                "Pattern exceeds maximum length of $MAX_PATTERN_LENGTH characters.",
            )
        }
        if (inputText.length > MAX_INPUT_LENGTH) {
            return@withContext RegexExecutionResult.Error(
                "Input exceeds linear regex limit of $MAX_INPUT_LENGTH characters.",
            )
        }

        val unsupportedHint = detectUnsupportedPcreConstruct(patternText)
        var flags = 0
        if (caseInsensitive) flags = flags or Pattern.CASE_INSENSITIVE
        if (multiline) flags = flags or Pattern.MULTILINE
        if (dotAll) flags = flags or Pattern.DOTALL

        val startNs = System.nanoTime()
        val compiled = try {
            Pattern.compile(patternText, flags)
        } catch (e: PatternSyntaxException) {
            return@withContext RegexExecutionResult.Error(
                message = e.description ?: e.message ?: "Invalid RE2 regular expression",
                unsupportedFeatureHint = unsupportedHint ?: "RE2 guarantees linear time and excludes lookarounds and backreferences.",
            )
        }

        val matcher = compiled.matcher(inputText)
        val spans = mutableListOf<MatchSpan>()
        var truncated = false
        while (matcher.find()) {
            currentCoroutineContext().ensureActive()
            if (spans.size >= MAX_MATCHES) {
                truncated = true
                break
            }
            val groupCount = matcher.groupCount()
            val groups = (1..groupCount).map { idx -> matcher.group(idx) }
            spans += MatchSpan(
                start = matcher.start(),
                end = matcher.end(),
                fullMatch = matcher.group(0) ?: "",
                groups = groups,
            )
            // Guard against infinite zero-length loop progression edge cases
            if (matcher.start() == matcher.end() && matcher.end() >= inputText.length) break
        }

        val replaced = replacement?.let { repl ->
            currentCoroutineContext().ensureActive()
            matcher.reset()
            matcher.replaceAll(repl)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        RegexExecutionResult.Success(
            matches = spans,
            truncated = truncated,
            replacedText = replaced,
            elapsedMillis = elapsedMs,
        )
    }

    private fun detectUnsupportedPcreConstruct(pattern: String): String? = when {
        pattern.contains("(?=") || pattern.contains("(?!") ||
            pattern.contains("(?<=") || pattern.contains("(?<!") ->
            "Lookahead/lookbehind assertions are intentionally unsupported in linear-time RE2."
        Regex("""\\[1-9]""").containsMatchIn(pattern) ->
            "Backreferences (e.g. \\1) are unsupported in linear-time RE2 to prevent ReDoS."
        else -> null
    }
}
