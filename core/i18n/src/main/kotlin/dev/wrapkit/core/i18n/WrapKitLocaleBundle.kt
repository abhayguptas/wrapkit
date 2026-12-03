package dev.wrapkit.core.i18n

import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * CLDR plural category identifiers supporting English/Hindi (one/other) and extensible to
 * future Slavic/Arabic scripts (zero/one/two/few/many/other).
 */
enum class PluralCategory {
    ZERO,
    ONE,
    TWO,
    FEW,
    MANY,
    OTHER,
}

@Serializable
data class LocalizedToolEntry(
    val title: String,
    val subtitle: String,
    val safetyNote: String? = null,
    val subGroup: String? = null,
    val keywords: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
    val options: Map<String, LocalizedOptionEntry> = emptyMap(),
)

@Serializable
data class LocalizedOptionEntry(
    val label: String,
    val placeholder: String = "",
    val choices: Map<String, String> = emptyMap(),
)

@Serializable
data class LocaleUiPayload(
    val strings: Map<String, String> = emptyMap(),
    val plurals: Map<String, Map<String, String>> = emptyMap(),
    val categories: Map<String, LocalizedCategoryEntry> = emptyMap(),
    val subGroups: Map<String, String> = emptyMap(),
    val sortOrders: Map<String, String> = emptyMap(),
    val fileTypes: Map<String, String> = emptyMap(),
)

@Serializable
data class LocalizedCategoryEntry(
    val title: String,
    val description: String,
)

/**
 * Resolved localized metadata for a single tool card/workbench header.
 */
data class ResolvedToolStrings(
    val title: String,
    val subtitle: String,
    val safetyNote: String?,
    val subGroup: String?,
    val searchTerms: List<String>,
    val options: Map<String, LocalizedOptionEntry>,
)

/**
 * Pure-JVM, offline-bundled i18n catalog supporting UI strings, CLDR plurals, Unicode bidirectional
 * isolates for mixed RTL/Indic strings, and 100%-covered tool/option translations.
 */
class WrapKitStrings private constructor(
    val languageTag: String,
    private val uiPayload: LocaleUiPayload,
    private val fallbackUi: LocaleUiPayload,
    private val toolCatalog: Map<String, LocalizedToolEntry>,
    private val fallbackTools: Map<String, LocalizedToolEntry>,
) {
    val isRtl: Boolean = LanguageCatalog.isRtl(languageTag)
    val usesComplexIndicMetrics: Boolean = LanguageCatalog.usesComplexIndicMetrics(languageTag)

    fun text(key: String, vararg args: Any): String {
        val template = uiPayload.strings[key] ?: fallbackUi.strings[key] ?: key
        return interpolate(template, args)
    }

    fun plural(key: String, count: Long, vararg extraArgs: Any): String {
        val forms = uiPayload.plurals[key] ?: fallbackUi.plurals[key]
        val cat = resolvePluralCategory(languageTag, count).name.lowercase(Locale.US)
        val template = forms?.get(cat) ?: forms?.get("other") ?: key
        val allArgs = Array<Any>(1 + extraArgs.size) { idx ->
            if (idx == 0) count else extraArgs[idx - 1]
        }
        return interpolate(template, allArgs)
    }

    fun categoryTitle(category: ToolCategory): String =
        uiPayload.categories[category.id]?.title
            ?: fallbackUi.categories[category.id]?.title
            ?: category.title

    fun categoryDescription(category: ToolCategory): String =
        uiPayload.categories[category.id]?.description
            ?: fallbackUi.categories[category.id]?.description
            ?: category.description

    fun subGroupLabel(rawSubGroup: String): String =
        uiPayload.subGroups[rawSubGroup] ?: fallbackUi.subGroups[rawSubGroup] ?: rawSubGroup

    fun sortOrderLabel(orderKey: String, defaultLabel: String): String =
        uiPayload.sortOrders[orderKey] ?: fallbackUi.sortOrders[orderKey] ?: defaultLabel

    fun fileTypeLabel(fileType: WrapKitFileType): String =
        uiPayload.fileTypes[fileType.name] ?: fallbackUi.fileTypes[fileType.name] ?: fileType.label

    fun resolveTool(def: ToolDefinition): ResolvedToolStrings {
        val loc = toolCatalog[def.id]
        val fb = fallbackTools[def.id]
        val mergedSearch = buildList {
            add(def.title)
            add(def.subtitle)
            addAll(def.keywords)
            if (loc != null) {
                add(loc.title)
                add(loc.subtitle)
                addAll(loc.keywords)
                addAll(loc.aliases)
            }
            if (fb != null) {
                addAll(fb.aliases)
            }
        }
        val localizedSub = loc?.subGroup ?: def.subGroup?.let { subGroupLabel(it) }
        return ResolvedToolStrings(
            title = loc?.title ?: fb?.title ?: def.title,
            subtitle = loc?.subtitle ?: fb?.subtitle ?: def.subtitle,
            safetyNote = loc?.safetyNote ?: fb?.safetyNote ?: def.safetyNote,
            subGroup = localizedSub,
            searchTerms = mergedSearch.distinct(),
            options = loc?.options ?: fb?.options ?: emptyMap(),
        )
    }

    fun optionLabel(toolId: String, optionKey: String, defaultLabel: String): String =
        toolCatalog[toolId]?.options?.get(optionKey)?.label
            ?: fallbackTools[toolId]?.options?.get(optionKey)?.label
            ?: defaultLabel

    fun optionPlaceholder(toolId: String, optionKey: String, defaultPlaceholder: String): String =
        toolCatalog[toolId]?.options?.get(optionKey)?.placeholder?.ifEmpty { null }
            ?: fallbackTools[toolId]?.options?.get(optionKey)?.placeholder?.ifEmpty { null }
            ?: defaultPlaceholder

    fun choiceLabel(toolId: String, optionKey: String, choiceKey: String, defaultLabel: String): String =
        toolCatalog[toolId]?.options?.get(optionKey)?.choices?.get(choiceKey)
            ?: fallbackTools[toolId]?.options?.get(optionKey)?.choices?.get(choiceKey)
            ?: defaultLabel

    private fun interpolate(template: String, args: Array<out Any>): String {
        if (args.isEmpty()) return template
        var res = template
        args.forEachIndexed { idx, arg ->
            val rendered = renderArg(arg)
            res = res.replace("{$idx}", rendered)
        }
        return res
    }

    private fun renderArg(arg: Any): String {
        val raw = arg.toString()
        // Wrap technical LTR identifiers (e.g. JSON, #4D6FFF, paths) in Unicode isolates inside non-English UI
        if (languageTag != "en" && raw.any { it in 'A'..'Z' || it in 'a'..'z' || it == '/' || it == '#' }) {
            return "\u2068$raw\u2069"
        }
        return raw
    }

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true }
        private val CACHE = ConcurrentHashMap<String, WrapKitStrings>()

        fun forTag(preferredTag: String): WrapKitStrings {
            val tag = LanguageCatalog.resolveEffectiveTag(preferredTag)
            return CACHE.getOrPut(tag) {
                val enUi = loadUi("en")
                val enTools = loadTools("en")
                val targetUi = if (tag == "en") enUi else loadUi(tag)
                val targetTools = if (tag == "en") enTools else loadTools(tag)
                WrapKitStrings(
                    languageTag = tag,
                    uiPayload = targetUi,
                    fallbackUi = enUi,
                    toolCatalog = targetTools,
                    fallbackTools = enTools,
                )
            }
        }

        fun loadUiRaw(tag: String): LocaleUiPayload = loadUi(tag)

        fun loadToolsRaw(tag: String): Map<String, LocalizedToolEntry> = loadTools(tag)

        private fun loadUi(tag: String): LocaleUiPayload {
            val text = readResource("/i18n/ui_$tag.json") ?: return LocaleUiPayload()
            return JSON.decodeFromString(LocaleUiPayload.serializer(), text)
        }

        private fun loadTools(tag: String): Map<String, LocalizedToolEntry> {
            val text = readResource("/i18n/tools_$tag.json") ?: return emptyMap()
            return JSON.decodeFromString(
                kotlinx.serialization.builtins.MapSerializer(
                    kotlinx.serialization.serializer<String>(),
                    LocalizedToolEntry.serializer(),
                ),
                text,
            )
        }

        private fun readResource(path: String): String? =
            WrapKitStrings::class.java.getResourceAsStream(path)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            }

        /**
         * Resolves CLDR plural category for a count cleanly across English, Hindi, and future scripts.
         */
        fun resolvePluralCategory(languageTag: String, count: Long): PluralCategory {
            val abs = kotlin.math.abs(count)
            val base = LanguageCatalog.normalizeTag(languageTag)
            return when (base) {
                "hi", "bn", "gu", "mr", "kn", "te" -> if (abs == 0L || abs == 1L) PluralCategory.ONE else PluralCategory.OTHER
                "ar" -> when {
                    abs == 0L -> PluralCategory.ZERO
                    abs == 1L -> PluralCategory.ONE
                    abs == 2L -> PluralCategory.TWO
                    abs % 100 in 3..10 -> PluralCategory.FEW
                    abs % 100 in 11..99 -> PluralCategory.MANY
                    else -> PluralCategory.OTHER
                }
                else -> if (abs == 1L) PluralCategory.ONE else PluralCategory.OTHER
            }
        }
    }
}
