package dev.wrapkit.engines.pure.social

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
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/** Offline URL tracking parameter stripper (utm_*, fbclid, gclid, si) and UTM campaign builder. */
class UtmLinkCleanerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "utm-link-cleaner",
        title = "Tracking Link Cleaner & UTM",
        subtitle = "Strip utm_*, fbclid, gclid, igshid, and si trackers offline or build UTM links",
        primaryCategory = ToolCategory.SOCIAL,
        categories = persistentSetOf(ToolCategory.SOCIAL, ToolCategory.SECURITY, ToolCategory.DEVELOPER),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Links & Captions",
        relatedToolIds = persistentListOf("url-codec", "qr-generator"),
        keywords = persistentListOf("utm", "tracking", "fbclid", "gclid", "link", "clean", "url"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "mode",
                label = "Mode",
                defaultKey = "clean",
                choices = listOf(
                    ChoiceItem("clean", "Strip Tracking Query Params"),
                    ChoiceItem("build", "Append Custom UTM Tags"),
                ),
            ),
            ToolOptionSpec.TextField("utm_source", "UTM Source (Build mode)", defaultValue = "newsletter"),
            ToolOptionSpec.TextField("utm_medium", "UTM Medium", defaultValue = "social"),
            ToolOptionSpec.TextField("utm_campaign", "UTM Campaign", defaultValue = "launch"),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val mode = opts["mode"] ?: "clean"
        var strippedCount = 0
        val outLines = raw.lines().map { line ->
            val t = line.trim()
            if (t.isEmpty()) return@map ""
            val uri = runCatching { URI(t) }.getOrNull() ?: return@map t
            val queryParams = uri.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.map { part ->
                val k = URLDecoder.decode(part.substringBefore('='), Charsets.UTF_8.name())
                val v = URLDecoder.decode(part.substringAfter('=', ""), Charsets.UTF_8.name())
                k to v
            }
            val cleaned = if (mode == "clean") {
                queryParams.filter { (k, _) ->
                    val lk = k.lowercase(Locale.US)
                    val drop = lk.startsWith("utm_") || lk in TRACKER_KEYS
                    if (drop) strippedCount++
                    !drop
                }
            } else {
                val extra = buildList {
                    opts["utm_source"]?.takeIf { it.isNotBlank() }?.let { add("utm_source" to it.trim()) }
                    opts["utm_medium"]?.takeIf { it.isNotBlank() }?.let { add("utm_medium" to it.trim()) }
                    opts["utm_campaign"]?.takeIf { it.isNotBlank() }?.let { add("utm_campaign" to it.trim()) }
                }
                (queryParams.filter { (k, _) -> !k.lowercase(Locale.US).startsWith("utm_") } + extra)
            }
            val newQuery = if (cleaned.isEmpty()) null else cleaned.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, Charsets.UTF_8.name())}=${URLEncoder.encode(v, Charsets.UTF_8.name())}"
            }
            URI(uri.scheme, uri.rawAuthority, uri.rawPath, newQuery, uri.rawFragment).toString()
        }
        return successText(
            text = outLines.joinToString("\n"),
            format = "URL",
            metrics = listOf(MetricItem("Trackers Removed", "$strippedCount")),
        )
    }

    private companion object {
        val TRACKER_KEYS = setOf("fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "igshid", "si", "ref_src", "vero_id")
    }
}

/** Formats social captions/bios with clean paragraph breaks and Unicode mathematical serif/bold styles. */
class SocialBioFormatterEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "social-bio-formatter",
        title = "Social Caption & Bio Formatter",
        subtitle = "Clean awkward Instagram/LinkedIn line breaks and apply Unicode bold/italic styles",
        primaryCategory = ToolCategory.SOCIAL,
        categories = persistentSetOf(ToolCategory.SOCIAL, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Links & Captions",
        relatedToolIds = persistentListOf("character-counter", "hashtag-dedup-manager"),
        keywords = persistentListOf("bio", "caption", "instagram", "linkedin", "unicode", "bold"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "style",
                label = "Unicode Style",
                defaultKey = "line_breaks",
                choices = listOf(
                    ChoiceItem("line_breaks", "Clean Blank-Line Breaks Only"),
                    ChoiceItem("sans_bold", "𝐒𝐚𝐧𝐬 𝐁𝐨𝐥𝐝 (Mathematical)"),
                    ChoiceItem("sans_italic", "𝘚𝘢𝘯𝘴 𝘐𝘵𝘢𝘭𝘪𝘤 (Mathematical)"),
                    ChoiceItem("mono", "𝙼𝚘𝚗𝚘𝚜𝚙𝚊𝚌𝚎 (Mathematical)"),
                ),
            ),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val style = extractOptions(input)["style"] ?: "line_breaks"
        val normalized = raw.lines().joinToString("\n") { line ->
            val trimmed = line.trimEnd()
            if (trimmed.isEmpty()) "\u2800" else trimmed
        }
        val transformed = when (style) {
            "sans_bold" -> mapMathAscii(raw, 0x1D5D4, 0x1D5EE, 0x1D7EC)
            "sans_italic" -> mapMathAscii(raw, 0x1D608, 0x1D622, null)
            "mono" -> mapMathAscii(raw, 0x1D670, 0x1D68A, 0x1D7F6)
            else -> normalized
        }
        return successText(
            text = transformed,
            format = "CAPTION",
            metrics = listOf(MetricItem("Chars", "${raw.length}"), MetricItem("IG Limit 2200", "${(raw.length * 100 / 2200).coerceAtMost(999)}%")),
        )
    }

    private fun mapMathAscii(text: String, upperBase: Int, lowerBase: Int, digitBase: Int?): String = buildString {
        for (ch in text) {
            val cp = when {
                ch in 'A'..'Z' -> upperBase + (ch - 'A')
                ch in 'a'..'z' -> lowerBase + (ch - 'a')
                digitBase != null && ch in '0'..'9' -> digitBase + (ch - '0')
                else -> ch.code
            }
            appendCodePoint(cp)
        }
    }
}

/** Deduplicates, normalizes # prefixes, sorts, and counts hashtags against platform limits. */
class HashtagDedupManagerEngine : ToolEngine<ToolInput, ToolOutput.TextResult> {
    override val definition = ToolDefinition(
        id = "hashtag-dedup-manager",
        title = "Hashtag Cleaner & Organizer",
        subtitle = "Normalize #tags, deduplicate sets, sort, and verify platform tag limits (30 max)",
        primaryCategory = ToolCategory.SOCIAL,
        categories = persistentSetOf(ToolCategory.SOCIAL, ToolCategory.TEXT),
        acceptedInputTypes = persistentSetOf(WrapKitFileType.TEXT),
        archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
        subGroup = "Links & Captions",
        keywords = persistentListOf("hashtag", "tags", "instagram", "tiktok", "youtube", "dedup"),
        options = persistentListOf(
            ToolOptionSpec.Choice(
                key = "order",
                label = "Order",
                defaultKey = "keep",
                choices = listOf(ChoiceItem("keep", "Keep First Seen"), ChoiceItem("az", "Sort A → Z"), ChoiceItem("len", "Short → Long")),
            ),
            ToolOptionSpec.Toggle("cap_30", "Limit to 30 tags", false),
        ),
    )

    override suspend fun validate(input: ToolInput, policy: ResourcePolicy): ValidationResult =
        validateTextInput(input, policy)

    override suspend fun execute(input: ToolInput, context: ToolExecutionContext): ToolResult<ToolOutput.TextResult> {
        val raw = extractTextPayload(input, context)
        val opts = extractOptions(input)
        val tokens = raw.split(Regex("[\\s,;]+"))
            .map { it.trim().trimStart('#').replace(Regex("[^\\p{L}\\p{N}_]"), "") }
            .filter { it.isNotEmpty() }
        val seen = linkedSetOf<String>()
        val deduped = tokens.filter { seen.add(it.lowercase(Locale.US)) }.map { "#$it" }
        val ordered = when (opts["order"]) {
            "az" -> deduped.sortedBy { it.lowercase(Locale.US) }
            "len" -> deduped.sortedWith(compareBy<String> { it.length }.thenBy { it })
            else -> deduped
        }
        val finalTags = if (opts["cap_30"]?.toBooleanStrictOrNull() == true) ordered.take(30) else ordered
        val warn = if (deduped.size > 30) listOf("${deduped.size} tags exceeds Instagram's 30-tag limit.") else emptyList()
        return successText(
            text = finalTags.joinToString(" "),
            format = "HASHTAGS",
            metrics = listOf(MetricItem("Input", "${tokens.size}"), MetricItem("Unique", "${deduped.size}")),
            warnings = warn,
        )
    }
}
