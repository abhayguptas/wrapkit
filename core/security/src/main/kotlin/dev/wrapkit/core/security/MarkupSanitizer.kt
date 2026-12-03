package dev.wrapkit.core.security

/**
 * Strips scripts, event handlers, foreignObjects, and remote resource references from untrusted
 * SVG and HTML/Markdown payloads before local rendering.
 */
object MarkupSanitizer {

    data class SanitizationReport(
        val sanitizedMarkup: String,
        val removedScriptsCount: Int,
        val removedEventHandlersCount: Int,
        val removedExternalRefsCount: Int,
        val removedForeignObjectsCount: Int,
    )

    private val dangerousTagRegex = Regex(
        """<\s*(script|iframe|object|embed|applet|meta)\b[^>]*>[\s\S]*?<\s*/\s*\1\s*>|<\s*(script|iframe|object|embed|applet|meta)\b[^>]*/?\s*>""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val foreignObjectRegex = Regex(
        """<\s*foreignObject\b[^>]*>[\s\S]*?<\s*/\s*foreignObject\s*>|<\s*foreignObject\b[^>]*/?\s*>""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val eventAttrRegex = Regex(
        """\s+on[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val dangerousUriAttrRegex = Regex(
        """\s+(href|xlink:href|src|action|formaction)\s*=\s*(?:"\s*(?:javascript:|vbscript:|data:text/html|https?://|//)[^"]*"""" +
            """|'\s*(?:javascript:|vbscript:|data:text/html|https?://|//)[^']*')""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val cssUrlExternalRegex = Regex(
        """url\(\s*['"]?\s*(?:https?://|//|javascript:)[^)]*\)""",
        setOf(RegexOption.IGNORE_CASE),
    )

    fun sanitize(raw: String): SanitizationReport {
        var current = raw

        val scripts = dangerousTagRegex.findAll(current).count()
        current = dangerousTagRegex.replace(current, "")

        val foreigns = foreignObjectRegex.findAll(current).count()
        current = foreignObjectRegex.replace(current, "")

        val events = eventAttrRegex.findAll(current).count()
        current = eventAttrRegex.replace(current, "")

        val attrRefs = dangerousUriAttrRegex.findAll(current).count()
        current = dangerousUriAttrRegex.replace(current, "")

        val cssRefs = cssUrlExternalRegex.findAll(current).count()
        current = cssUrlExternalRegex.replace(current, "none")

        return SanitizationReport(
            sanitizedMarkup = current,
            removedScriptsCount = scripts,
            removedEventHandlersCount = events,
            removedExternalRefsCount = attrRefs + cssRefs,
            removedForeignObjectsCount = foreigns,
        )
    }
}
