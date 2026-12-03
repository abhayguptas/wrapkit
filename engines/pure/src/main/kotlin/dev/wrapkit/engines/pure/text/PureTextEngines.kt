package dev.wrapkit.engines.pure.text

import dev.wrapkit.core.model.ChoiceItem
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
import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale
import kotlin.math.ceil

class WordCounterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "word-counter",
        title = "Word Counter",
        subtitle = "Words, characters, sentences, unique terms, and reading time",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.MARKDOWN),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        isFeatured = true,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("character-counter", "text-cleaner", "case-converter"),
        keywords = persistentListOf("words", "reading time", "count", "analytics"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val text = extractTextPayload(input, context)
        context.checkCancelled()
        val words = Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N}’'-]*""").findAll(text).map { it.value }.toList()
        val uniqueWords = words.map { it.lowercase() }.toSet().size
        val graphemes = countGraphemes(text)
        val charsNoSpaces = countGraphemes(text.filterNot { it.isWhitespace() })
        val lines = if (text.isEmpty()) 0 else text.lines().size
        val paragraphs = text.split(Regex("""\r?\n\s*\r?\n""")).count { it.isNotBlank() }
        val sentences = Regex("""[^.!?।॥]+[.!?।॥]+""").findAll(text).count().let {
            if (it == 0 && text.isNotBlank()) 1 else it
        }
        val readMinutes = if (words.isEmpty()) "0s" else formatDurationSeconds(ceil(words.size / 225.0 * 60.0).toInt())
        val speakMinutes = if (words.isEmpty()) "0s" else formatDurationSeconds(ceil(words.size / 135.0 * 60.0).toInt())
        val utf8Bytes = text.encodeToByteArray().size

        val summary = buildString {
            appendLine("Words: ${words.size}")
            appendLine("Unique words: $uniqueWords")
            appendLine("Graphemes (visual chars): $graphemes (UTF-16 units: ${text.length})")
            appendLine("Characters (no spaces): $charsNoSpaces")
            appendLine("Sentences: $sentences")
            appendLine("Paragraphs: $paragraphs")
            appendLine("Lines: $lines")
            appendLine("Reading time (~225 wpm): $readMinutes")
            appendLine("Speaking time (~135 wpm): $speakMinutes")
            append("UTF-8 Size: $utf8Bytes bytes")
        }

        return successText(
            text = summary,
            format = "STATS",
            metrics = listOf(
                MetricItem("Words", words.size.toString()),
                MetricItem("Chars", graphemes.toString()),
                MetricItem("Read time", readMinutes),
                MetricItem("Unique", uniqueWords.toString()),
            ),
        )
    }

    private fun countGraphemes(text: String): Int {
        if (text.isEmpty()) return 0
        val it = BreakIterator.getCharacterInstance(Locale.ROOT)
        it.setText(text)
        var count = 0
        while (it.next() != BreakIterator.DONE) count++
        return count
    }

    private fun formatDurationSeconds(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    }
}

class CharacterCounterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "character-counter",
        title = "Character Counter",
        subtitle = "Characters, whitespace, digits, punctuation, and UTF-8 bytes",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.SOCIAL),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("word-counter", "case-converter"),
        keywords = persistentListOf("characters", "bytes", "length", "social limit"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy, allowEmpty = true)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val text = extractTextPayload(input, context)
        context.checkCancelled()
        val letters = text.count { it.isLetter() }
        val digits = text.count { it.isDigit() }
        val whitespace = text.count { it.isWhitespace() }
        val punctuation = text.length - letters - digits - whitespace
        val utf8Bytes = text.encodeToByteArray().size

        val report = buildString {
            appendLine("Total characters: ${text.length}")
            appendLine("Without spaces: ${text.length - whitespace}")
            appendLine("Letters: $letters")
            appendLine("Digits: $digits")
            appendLine("Whitespace: $whitespace")
            appendLine("Symbols & punctuation: $punctuation")
            appendLine("UTF-8 bytes: $utf8Bytes")
            appendLine()
            appendLine("Platform Fit:")
            appendLine("• X / Twitter (280): ${280 - text.length} remaining")
            appendLine("• Instagram Caption (2,200): ${2200 - text.length} remaining")
            append("• LinkedIn Post (3,000): ${3000 - text.length} remaining")
        }

        return successText(
            text = report,
            format = "COUNT",
            metrics = listOf(
                MetricItem("Chars", text.length.toString()),
                MetricItem("No Spaces", (text.length - whitespace).toString()),
                MetricItem("UTF-8 Bytes", utf8Bytes.toString()),
            ),
        )
    }
}

class CaseConverterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "case-converter",
        title = "Case Converter",
        subtitle = "UPPER, lower, Title, Sentence, camelCase, PascalCase, snake_case",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("text-cleaner", "word-counter"),
        keywords = persistentListOf("case", "camelCase", "snake_case", "PascalCase", "kebab"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Target Case",
                defaultKey = "title",
                choices = listOf(
                    ChoiceItem("upper", "UPPERCASE"),
                    ChoiceItem("lower", "lowercase"),
                    ChoiceItem("title", "Title Case"),
                    ChoiceItem("sentence", "Sentence case"),
                    ChoiceItem("camel", "camelCase"),
                    ChoiceItem("pascal", "PascalCase"),
                    ChoiceItem("snake", "snake_case"),
                    ChoiceItem("kebab", "kebab-case"),
                    ChoiceItem("constant", "CONSTANT_CASE"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val text = extractTextPayload(input, context)
        context.checkCancelled()
        val mode = extractOptions(input)["mode"] ?: "title"
        val converted = when (mode) {
            "upper" -> text.uppercase()
            "lower" -> text.lowercase()
            "title" -> toTitleCase(text)
            "sentence" -> toSentenceCase(text)
            "camel" -> text.lines().joinToString("\n") { toIdentifierWords(it).toCamelCase() }
            "pascal" -> text.lines().joinToString("\n") { toIdentifierWords(it).toPascalCase() }
            "snake" -> text.lines().joinToString("\n") { toIdentifierWords(it).joinToString("_") { w -> w.lowercase() } }
            "kebab" -> text.lines().joinToString("\n") { toIdentifierWords(it).joinToString("-") { w -> w.lowercase() } }
            "constant" -> text.lines().joinToString("\n") { toIdentifierWords(it).joinToString("_") { w -> w.uppercase() } }
            else -> text
        }
        return successText(
            text = converted,
            format = mode.uppercase(),
            metrics = listOf(MetricItem("Lines", converted.lines().size.toString())),
        )
    }

    private fun toTitleCase(input: String): String =
        input.lowercase().split(Regex("""(?<=\s)|(?=\s)""")).joinToString("") { token ->
            if (token.isBlank()) token else token.replaceFirstChar { it.uppercaseChar() }
        }

    private fun toSentenceCase(input: String): String {
        val sb = StringBuilder(input.length)
        var capitalizeNext = true
        for (ch in input.lowercase()) {
            if (capitalizeNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capitalizeNext = false
            } else {
                sb.append(ch)
                if (ch == '.' || ch == '!' || ch == '?' || ch == '\n') {
                    capitalizeNext = true
                }
            }
        }
        return sb.toString()
    }

    private fun toIdentifierWords(line: String): List<String> =
        line.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            .split(Regex("""[^A-Za-z0-9]+"""))
            .filter { it.isNotEmpty() }

    private fun List<String>.toCamelCase(): String =
        mapIndexed { idx, w ->
            val lower = w.lowercase()
            if (idx == 0) lower else lower.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("")

    private fun List<String>.toPascalCase(): String =
        joinToString("") { it.lowercase().replaceFirstChar { c -> c.uppercaseChar() } }
}

class TextCleanerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "text-cleaner",
        title = "Text Cleaner",
        subtitle = "Trim, dedupe, sort lines, collapse whitespace, and normalize",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("word-counter", "case-converter", "csv-cleaner"),
        keywords = persistentListOf("clean", "dedupe", "trim", "sort lines", "whitespace"),
        options = persistentListOf(
            ToolOptionSpec.Toggle("trimLines", "Trim each line", true),
            ToolOptionSpec.Toggle("removeEmpty", "Remove empty lines", true),
            ToolOptionSpec.Toggle("dedupe", "Remove duplicate lines", false),
            ToolOptionSpec.Toggle("sortAsc", "Sort lines A–Z", false),
            ToolOptionSpec.Toggle("collapseSpaces", "Collapse repeated spaces", false),
            ToolOptionSpec.Toggle("stripHtml", "Strip HTML tags", false),
            ToolOptionSpec.Toggle("normalizeUnicode", "Normalize Unicode (NFC)", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        var text = extractTextPayload(input, context)
        context.checkCancelled()
        val opts = extractOptions(input)

        if (opts["normalizeUnicode"] == "true") {
            text = Normalizer.normalize(text, Normalizer.Form.NFC)
        }
        if (opts["stripHtml"] == "true") {
            text = text.replace(Regex("<[^>]+>"), "")
        }

        var lines = text.lines()
        val initialLines = lines.size

        if (opts["trimLines"] != "false") {
            lines = lines.map { it.trim() }
        }
        if (opts["collapseSpaces"] == "true") {
            lines = lines.map { it.replace(Regex("""[ \t]+"""), " ") }
        }
        if (opts["removeEmpty"] != "false") {
            lines = lines.filter { it.isNotEmpty() }
        }
        if (opts["dedupe"] == "true") {
            lines = lines.distinct()
        }
        if (opts["sortAsc"] == "true") {
            lines = lines.sorted()
        }

        val result = lines.joinToString("\n")
        return successText(
            text = result,
            format = "CLEANED",
            metrics = listOf(
                MetricItem("Before", "$initialLines lines"),
                MetricItem("After", "${lines.size} lines"),
            ),
        )
    }
}

class MarkdownPreviewEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "markdown-preview",
        title = "Markdown Preview",
        subtitle = "Sanitized offline Markdown preview blocking scripts and remote images",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.MARKDOWN, WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        acceptsFiles = true,
        relatedToolIds = persistentListOf("word-counter", "text-cleaner"),
        keywords = persistentListOf("markdown", "md", "preview", "sanitized", "readme"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        context.checkCancelled()
        val warnings = mutableListOf<String>()

        // Strip raw embedded HTML script/event handlers and neutralize remote image fetches
        var sanitized = raw.replace(
            Regex("""<\s*(script|iframe|object|embed)\b[^>]*>[\s\S]*?<\s*/\s*\1\s*>""", RegexOption.IGNORE_CASE),
            "",
        )
        val scriptMatches = raw.length - sanitized.length
        if (scriptMatches > 0) warnings += "Removed unsafe embedded HTML tag blocks."

        val remoteImageRegex = Regex("""!\[([^\]]*)\]\((https?://[^)\s]+)\)""", RegexOption.IGNORE_CASE)
        val remoteImgCount = remoteImageRegex.findAll(sanitized).count()
        if (remoteImgCount > 0) {
            sanitized = remoteImageRegex.replace(sanitized) { match ->
                "[Blocked remote image: ${match.groupValues[1].ifBlank { match.groupValues[2] }}]"
            }
            warnings += "Blocked $remoteImgCount remote image URL(s) under Network Isolation Policy."
        }

        val rendered = renderReadableMarkdown(sanitized)
        return successText(
            text = rendered,
            format = "MARKDOWN",
            metrics = listOf(
                MetricItem("Lines", raw.lines().size.toString()),
                MetricItem("Headings", raw.lines().count { it.trimStart().startsWith("#") }.toString()),
            ),
            warnings = warnings,
            markdown = true,
        )
    }

    private fun renderReadableMarkdown(md: String): String {
        return md.lines().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("### ") -> "▸ ${trimmed.removePrefix("### ").uppercase()}"
                trimmed.startsWith("## ") -> "■ ${trimmed.removePrefix("## ")}"
                trimmed.startsWith("# ") -> "█ ${trimmed.removePrefix("# ").uppercase()}"
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> "  • ${trimmed.drop(2)}"
                trimmed.startsWith("> ") -> "  │ ${trimmed.removePrefix("> ")}"
                else -> line
            }
        }
    }
}
