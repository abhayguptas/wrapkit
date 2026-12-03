package dev.wrapkit.engines.pure.text

import com.google.re2j.Pattern
import dev.wrapkit.core.i18n.IndicTransliterator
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
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Normalizes diacritics and converts headings or filenames into URL-safe slugs. */
class SlugifyTextEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "slugify-text",
        title = "Slug & Filename Sanitizer",
        subtitle = "Convert titles or batch lines into clean kebab-case, snake_case, or safe filenames",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Clean & Format",
        relatedToolIds = persistentListOf("case-converter", "text-cleaner"),
        keywords = persistentListOf("slug", "url", "kebab", "filename", "sanitize", "ascii"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "sep",
                label = "Separator",
                defaultKey = "-",
                choices = listOf(ChoiceItem("-", "Hyphen (kebab-case)"), ChoiceItem("_", "Underscore (snake_case)")),
            ),
            ToolOptionSpec.Toggle("lowercase", "Lowercase output", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val sep = if (opts["sep"] == "_") "_" else "-"
        val lower = opts["lowercase"]?.toBooleanStrictOrNull() ?: true
        val lines = raw.lines().map { line ->
            val transliterated = IndicTransliterator.toLatin(line)
            val nfd = Normalizer.normalize(transliterated, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            val spacedCamel = nfd.replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            val cased = if (lower) spacedCamel.lowercase(Locale.US) else spacedCamel
            cased.replace(Regex("[^A-Za-z0-9]+"), sep).trim(sep.first())
        }
        val out = lines.joinToString("\n")
        return successText(out, format = "SLUG", metrics = listOf(MetricItem("Lines", "${lines.size}")))
    }
}

/** Sorts, deduplicates, reverses, wraps, or cryptographically shuffles line lists. */
class SortDedupLinesEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "sort-dedup-lines",
        title = "Line Sorter & Deduplicator",
        subtitle = "Sort A–Z, numeric, deduplicate lines, reverse order, wrap width, or shuffle",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DATA),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Clean & Format",
        relatedToolIds = persistentListOf("list-set-ops", "text-cleaner"),
        keywords = persistentListOf("sort", "unique", "dedup", "shuffle", "lines", "reverse"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Action",
                defaultKey = "az",
                choices = listOf(
                    ChoiceItem("az", "Sort A → Z"),
                    ChoiceItem("za", "Sort Z → A"),
                    ChoiceItem("num", "Numeric Sort"),
                    ChoiceItem("len", "Sort by Length"),
                    ChoiceItem("dedup", "Deduplicate (Keep Order)"),
                    ChoiceItem("reverse", "Reverse Line Order"),
                    ChoiceItem("shuffle", "Random Shuffle"),
                ),
            ),
            ToolOptionSpec.Toggle("dedup_first", "Also deduplicate lines", true),
            ToolOptionSpec.Toggle("drop_blank", "Remove empty lines", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val mode = opts["mode"] ?: "az"
        val dedup = opts["dedup_first"]?.toBooleanStrictOrNull() ?: true
        val dropBlank = opts["drop_blank"]?.toBooleanStrictOrNull() ?: true
        var list = raw.lines()
        if (dropBlank) list = list.filter { it.isNotBlank() }
        val inputCount = list.size
        if (dedup || mode == "dedup") list = list.distinct()
        val outList = when (mode) {
            "az" -> list.sorted()
            "za" -> list.sortedDescending()
            "num" -> list.sortedBy { it.trim().toDoubleOrNull() ?: Double.MAX_VALUE }
            "len" -> list.sortedWith(compareBy<String> { it.length }.thenBy { it })
            "reverse" -> list.reversed()
            "shuffle" -> list.toMutableList().apply { shuffle(SecureRandom()) }
            else -> list
        }
        return successText(
            text = outList.joinToString("\n"),
            format = "LINES",
            metrics = listOf(MetricItem("In", "$inputCount"), MetricItem("Out", "${outList.size}")),
        )
    }
}

/** Translates text to and from International Morse Code and the NATO phonetic alphabet. */
class MorseNatoCodecEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "morse-nato-codec",
        title = "Morse & NATO Phonetic Codec",
        subtitle = "Convert plain text <-> International Morse Code or NATO phonetic callsigns",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.UTILITIES),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Translate & Codecs",
        keywords = persistentListOf("morse", "nato", "phonetic", "alpha", "bravo", "sos"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Conversion",
                defaultKey = "to_morse",
                choices = listOf(
                    ChoiceItem("to_morse", "Text → Morse Code"),
                    ChoiceItem("from_morse", "Morse Code → Text"),
                    ChoiceItem("to_nato", "Text → NATO Phonetic"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context).trim()
        val mode = extractOptions(input)["mode"] ?: "to_morse"
        val out = when (mode) {
            "from_morse" -> raw.split(Regex("\\s*/\\s*|\\s{3,}"))
                .joinToString(" ") { word ->
                    word.trim().split(Regex("\\s+")).mapNotNull { REV_MORSE[it] }.joinToString("")
                }
            "to_nato" -> raw.uppercase(Locale.US).mapNotNull { ch ->
                when {
                    ch == ' ' -> "[space]"
                    NATO.containsKey(ch) -> NATO[ch]
                    else -> ch.toString()
                }
            }.joinToString(" ")
            else -> raw.uppercase(Locale.US).split(Regex("\\s+")).joinToString(" / ") { word ->
                word.mapNotNull { MORSE[it] }.joinToString(" ")
            }
        }
        return successText(out, format = mode.uppercase(Locale.US))
    }

    private companion object {
        val MORSE = mapOf(
            'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
            'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
            'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
            'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
            'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
            'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--",
            '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..",
            '9' to "----.", '.' to ".-.-.-", ',' to "--..--", '?' to "..--..",
        )
        val REV_MORSE = MORSE.entries.associate { it.value to it.key }
        val NATO = mapOf(
            'A' to "Alfa", 'B' to "Bravo", 'C' to "Charlie", 'D' to "Delta", 'E' to "Echo",
            'F' to "Foxtrot", 'G' to "Golf", 'H' to "Hotel", 'I' to "India", 'J' to "Juliett",
            'K' to "Kilo", 'L' to "Lima", 'M' to "Mike", 'N' to "November", 'O' to "Oscar",
            'P' to "Papa", 'Q' to "Quebec", 'R' to "Romeo", 'S' to "Sierra", 'T' to "Tango",
            'U' to "Uniform", 'V' to "Victor", 'W' to "Whiskey", 'X' to "X-ray", 'Y' to "Yankee",
            'Z' to "Zulu", '0' to "Zero", '1' to "One", '2' to "Two", '3' to "Three",
            '4' to "Four", '5' to "Five", '6' to "Six", '7' to "Seven", '8' to "Eight", '9' to "Nine",
        )
    }
}

/** Extracts emails, URLs, IPv4 addresses, hashtags, or numbers offline in linear time via RE2/J. */
class RegexEntityExtractorEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "regex-extract-entities",
        title = "Entity Extractor (Emails/URLs/IPs)",
        subtitle = "Extract structured entities offline using ReDoS-safe RE2/J linear regexes",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DATA, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT, WrapKitFileType.CSV),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Extract & Analyze",
        relatedToolIds = persistentListOf("regex-tester", "text-redactor"),
        keywords = persistentListOf("extract", "email", "url", "ipv4", "hashtag", "numbers", "re2j"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "kind",
                label = "Extract Target",
                defaultKey = "email",
                choices = listOf(
                    ChoiceItem("email", "Email Addresses"),
                    ChoiceItem("url", "HTTP/HTTPS URLs"),
                    ChoiceItem("ipv4", "IPv4 Addresses"),
                    ChoiceItem("hashtag", "Hashtags (#tag)"),
                    ChoiceItem("number", "Numbers / Decimals"),
                ),
            ),
            ToolOptionSpec.Toggle("unique", "Deduplicate matches", true),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val kind = opts["kind"] ?: "email"
        val unique = opts["unique"]?.toBooleanStrictOrNull() ?: true
        val regex = when (kind) {
            "url" -> """https?://[^\s<>"'\)]+"""
            "ipv4" -> """\b(?:(?:25[0-5]|2[0-4]\d|[01]?\d\d?)\.){3}(?:25[0-5]|2[0-4]\d|[01]?\d\d?)\b"""
            "hashtag" -> """#[A-Za-z0-9_]{2,}"""
            "number" -> """-?\b\d+(?:\.\d+)?\b"""
            else -> """[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}"""
        }
        val matcher = Pattern.compile(regex).matcher(raw)
        val matches = mutableListOf<String>()
        while (matcher.find() && matches.size < 20_000) {
            context.checkCancelled()
            matches += matcher.group()
        }
        val finalList = if (unique) matches.distinct() else matches
        if (finalList.isEmpty()) {
            return ToolResult.Failure("No $kind entities found in input.", "NO_ENTITIES_FOUND")
        }
        return successText(
            text = finalList.joinToString("\n"),
            format = kind.uppercase(Locale.US),
            metrics = listOf(MetricItem("Extracted", "${finalList.size}"), MetricItem("Total", "${matches.size}")),
        )
    }
}

/** Scans text for zero-width spaces, RTL overrides, BOMs, and strips hidden Unicode controls. */
class InvisibleCharCleanerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "invisible-char-cleaner",
        title = "Invisible Unicode & ZWSP Audit",
        subtitle = "Detect hidden zero-width, BOM, RTL-override characters and clean pasted text",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Clean & Format",
        keywords = persistentListOf("zero-width", "zwsp", "unicode", "invisible", "bidi", "spoof"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        var strippedCount = 0
        var nbspFixed = 0
        val out = StringBuilder(raw.length)
        val warnings = mutableListOf<String>()
        for (ch in raw) {
            context.checkCancelled()
            when (ch.code) {
                0x200B, 0x200C, 0x200D, 0x2060, 0xFEFF,
                0x202A, 0x202B, 0x202C, 0x202D, 0x202E, 0x2066, 0x2067, 0x2068, 0x2069,
                -> {
                    strippedCount++
                    if (ch.code in 0x202A..0x202E && warnings.isEmpty()) {
                        warnings += "Bidirectional override character stripped (potential filename/code spoofing vector)."
                    }
                }
                0x00A0, 0x2002, 0x2003, 0x2009 -> {
                    nbspFixed++
                    out.append(' ')
                }
                else -> out.append(ch)
            }
        }
        return successText(
            text = out.toString(),
            format = "CLEAN TEXT",
            metrics = listOf(MetricItem("Invisible Stripped", "$strippedCount"), MetricItem("NBSP Fixed", "$nbspFixed")),
            warnings = warnings,
        )
    }
}

/** Dual-input similarity checker reporting Levenshtein distance and Jaccard token overlap. */
class TextSimilarityEngine : ToolEngine<ToolInput, ToolOutput.StructuredInspectorResult> {
    override val definition = ToolDefinition(
        id = "similarity-levenshtein",
        title = "Text Similarity & Edit Distance",
        subtitle = "Compare two strings with Levenshtein distance and word Jaccard overlap",
        primaryCategory = ToolCategory.TEXT,
        categories = persistentSetOf(ToolCategory.TEXT, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.DIFF_INSPECTOR,
        subGroup = "Extract & Analyze",
        relatedToolIds = persistentListOf("text-diff"),
        keywords = persistentListOf("levenshtein", "similarity", "distance", "jaccard", "fuzzy"),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult {
        val text = input as? ToolInput.Text ?: return ValidationResult.Invalid("Compare two text blocks in A and B.")
        if (text.text.length > 25_000 || text.secondaryText.length > 25_000) {
            return ValidationResult.Invalid("Compare inputs up to 25,000 characters.")
        }
        if (text.text.isEmpty() && text.secondaryText.isEmpty()) {
            return ValidationResult.Invalid("Enter text in Input A and Input B.")
        }
        return ValidationResult.Valid
    }

    override suspend fun execute(
        input: ToolInput,
        context: ToolExecutionContext,
    ): ToolResult<ToolOutput.StructuredInspectorResult> {
        val text = input as? ToolInput.Text ?: return ToolResult.Failure("Dual text input expected.", "INVALID_INPUT")
        val a = text.text
        val b = text.secondaryText
        val dist = levenshteinBounded(a.take(4_000), b.take(4_000), context)
        val maxLen = max(1, max(a.take(4_000).length, b.take(4_000).length))
        val charSim = ((1.0 - dist.toDouble() / maxLen) * 100.0).coerceIn(0.0, 100.0)

        val tokA = a.lowercase(Locale.US).split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()
        val tokB = b.lowercase(Locale.US).split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()
        val union = (tokA + tokB).size.coerceAtLeast(1)
        val jaccard = (tokA.intersect(tokB).size.toDouble() / union) * 100.0

        val entries = listOf(
            "Levenshtein Edit Distance" to "$dist ops",
            "Character Similarity" to String.format(Locale.US, "%.2f%%", charSim),
            "Word Jaccard Similarity" to String.format(Locale.US, "%.2f%%", jaccard),
            "Exact Match" to if (a == b) "YES" else "NO",
            "Shared Unique Tokens" to "${tokA.intersect(tokB).size} / $union",
        )
        return ToolResult.Success(
            ToolOutput.StructuredInspectorResult(
                title = "TEXT SIMILARITY REPORT",
                sections = listOf(InspectorSection("COMPARISON METRICS", entries)),
                rawSummaryText = entries.joinToString("\n") { "${it.first}: ${it.second}" },
            ),
        )
    }

    private fun levenshteinBounded(a: String, b: String, context: ToolExecutionContext): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            if (i % 64 == 0) context.checkCancelled()
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }
}
