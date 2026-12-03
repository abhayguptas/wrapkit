package dev.wrapkit.core.catalog

import dev.wrapkit.core.model.RecentToolUsage
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.WrapKitFileType

enum class ToolSortOrder(val label: String) {
    RECOMMENDED("Recommended"),
    RECENTLY_USED("Recently used"),
    A_Z("A–Z"),
}

/**
 * Canonical deduplicated registry of verified WrapKit tools.
 * Every visible entry strictly maps 1:1 to a concrete ToolEngine implementation.
 */
class ToolRegistry(
    engines: List<ToolEngine<out ToolInput, out ToolOutput>>,
) {
    private val engineById: Map<String, ToolEngine<out ToolInput, out ToolOutput>>
    val definitions: List<ToolDefinition>

    init {
        val map = LinkedHashMap<String, ToolEngine<out ToolInput, out ToolOutput>>()
        for (engine in engines) {
            val id = engine.definition.id
            require(!map.containsKey(id)) { "Duplicate tool ID registered: $id" }
            map[id] = engine
        }
        engineById = map
        definitions = map.values.map { it.definition }
    }

    fun getDefinition(toolId: String): ToolDefinition? = engineById[toolId]?.definition

    fun getEngine(toolId: String): ToolEngine<out ToolInput, out ToolOutput>? = engineById[toolId]

    fun countForCategory(category: ToolCategory): Int =
        definitions.count { category in it.categories }

    fun subGroupsForCategory(category: ToolCategory): List<String> =
        definitions
            .filter { category in it.categories }
            .mapNotNull { it.subGroup }
            .distinct()
            .sorted()

    fun featuredTools(limit: Int = 6): List<ToolDefinition> =
        definitions.filter { it.isFeatured }.take(limit)

    fun queryCategory(
        category: ToolCategory,
        sort: ToolSortOrder = ToolSortOrder.RECOMMENDED,
        filterFileType: WrapKitFileType? = null,
        filterQuery: String = "",
        recentUsage: Map<String, RecentToolUsage> = emptyMap(),
        filterSubGroup: String? = null,
    ): List<ToolDefinition> {
        val q = filterQuery.trim()
        val filtered = definitions.filter { def ->
            category in def.categories &&
                (filterFileType == null || filterFileType in def.acceptedInputTypes) &&
                (filterSubGroup == null || def.subGroup == filterSubGroup) &&
                (q.isEmpty() || matchesQuery(def, q))
        }
        return sortTools(filtered, sort, recentUsage)
    }

    fun search(
        query: String,
        filterCategory: ToolCategory? = null,
        recentUsage: Map<String, RecentToolUsage> = emptyMap(),
    ): List<ToolDefinition> {
        val trimmed = query.trim()
        val candidates = if (filterCategory == null) {
            definitions
        } else {
            definitions.filter { filterCategory in it.categories }
        }
        if (trimmed.isEmpty()) {
            return sortTools(candidates, ToolSortOrder.RECOMMENDED, recentUsage)
        }
        return candidates
            .mapNotNull { def ->
                val score = scoreMatch(def, trimmed)
                if (score > 0) def to score else null
            }
            .sortedWith(
                compareByDescending<Pair<ToolDefinition, Int>> { it.second }
                    .thenByDescending { recentUsage[it.first.id]?.lastUsedEpochMs ?: 0L }
                    .thenBy { it.first.title },
            )
            .map { it.first }
    }

    fun suggestForFiles(fileTypes: Set<WrapKitFileType>, fileCount: Int): List<ToolDefinition> {
        if (fileTypes.isEmpty()) return emptyList()
        return definitions
            .filter { def ->
                def.acceptsFiles &&
                    def.acceptedInputTypes.any { it in fileTypes } &&
                    (fileCount <= 1 || def.acceptsMultipleFiles)
            }
            .sortedWith(
                compareByDescending<ToolDefinition> { it.isFeatured }
                    .thenByDescending { it.acceptedInputTypes.count { t -> t in fileTypes } }
                    .thenBy { it.title },
            )
    }

    fun suggestForPastedText(text: String): List<ToolDefinition> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val preferredIds = mutableListOf<String>()
        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) ||
            (trimmed.startsWith("[") && trimmed.endsWith("]"))
        ) {
            preferredIds += listOf("json-formatter", "json-validator", "csv-viewer")
        }
        if (trimmed.startsWith("curl ", ignoreCase = true)) {
            preferredIds += listOf("curl-command-parser", "json-formatter")
        }
        if (trimmed.contains("-----BEGIN CERTIFICATE-----")) {
            preferredIds += listOf("pem-cert-inspector", "hash-generator")
        }
        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            preferredIds += listOf("totp-2fa-inspector")
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.contains("%20") || trimmed.contains("%3A")
        ) {
            preferredIds += listOf("utm-link-cleaner", "url-codec", "qr-generator", "hash-generator")
        }
        if (trimmed.lines().size >= 2 && trimmed.lines().take(3).all { it.contains(",") }) {
            preferredIds += listOf("csv-viewer", "csv-cleaner")
        }
        if (trimmed.contains("# ") || trimmed.contains("**") || trimmed.contains("```")) {
            preferredIds += listOf("markdown-preview", "word-counter", "text-cleaner")
        }
        if (Regex("^[A-Za-z0-9+/=_-]{16,}$").matches(trimmed)) {
            preferredIds += listOf("base64-codec", "hash-generator")
        }
        preferredIds += listOf("word-counter", "case-converter", "text-cleaner", "text-redactor", "regex-tester")
        return preferredIds.distinct().mapNotNull { getDefinition(it) }
    }

    private fun sortTools(
        items: List<ToolDefinition>,
        sort: ToolSortOrder,
        recentUsage: Map<String, RecentToolUsage>,
    ): List<ToolDefinition> = when (sort) {
        ToolSortOrder.RECOMMENDED -> items.sortedWith(
            compareByDescending<ToolDefinition> { it.isFeatured }
                .thenBy { it.title },
        )
        ToolSortOrder.RECENTLY_USED -> items.sortedWith(
            compareByDescending<ToolDefinition> { recentUsage[it.id]?.lastUsedEpochMs ?: 0L }
                .thenBy { it.title },
        )
        ToolSortOrder.A_Z -> items.sortedBy { it.title }
    }

    private fun matchesQuery(def: ToolDefinition, query: String): Boolean = scoreMatch(def, query) > 0

    private fun scoreMatch(def: ToolDefinition, query: String): Int {
        val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return 1
        val title = def.title.lowercase()
        val subtitle = def.subtitle.lowercase()
        val keywords = def.keywords.joinToString(" ").lowercase()
        val categories = def.categories.joinToString(" ") { it.title.lowercase() }
        val haystack = "$title $subtitle $keywords $categories"
        if (!terms.all { it in haystack }) return 0
        var score = 10
        if (title.startsWith(query.lowercase())) score += 100
        if (title.contains(query.lowercase())) score += 50
        if (terms.any { it in keywords }) score += 20
        return score
    }
}
