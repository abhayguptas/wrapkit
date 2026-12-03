package dev.wrapkit.core.i18n

import dev.wrapkit.core.model.NumeralMode
import java.util.Locale

/**
 * Describes a supported (or schema-reserved future) UI and conversion language in WrapKit.
 */
data class SupportedLanguage(
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val regionBadge: String,
    val samplePreview: String,
    val usesComplexIndicMetrics: Boolean = false,
    val isRtl: Boolean = false,
    val defaultNumeralMode: NumeralMode = NumeralMode.LATIN_WESTERN,
    val enabled: Boolean = false,
)

/**
 * Canonical registry of active and pre-wired future Indian & global languages.
 * Adding a new language only requires adding its JSON bundles under `/i18n/` and flipping `enabled = true`.
 */
object LanguageCatalog {
    val activeLanguages: List<SupportedLanguage> = listOf(
        SupportedLanguage(
            tag = "en",
            nativeName = "English",
            englishName = "English",
            regionBadge = "GLOBAL · LTR",
            samplePreview = "PDF · JSON · $100,000",
            usesComplexIndicMetrics = false,
            isRtl = false,
            defaultNumeralMode = NumeralMode.LATIN_WESTERN,
            enabled = true,
        ),
        SupportedLanguage(
            tag = "hi",
            nativeName = "हिन्दी",
            englishName = "Hindi",
            regionBadge = "भारत · देवनागरी",
            samplePreview = "देवनागरी · ₹१,२५,०००",
            usesComplexIndicMetrics = true,
            isRtl = false,
            defaultNumeralMode = NumeralMode.LATIN_INDIAN,
            enabled = true,
        ),
    )

    val roadmapLanguages: List<SupportedLanguage> = listOf(
        SupportedLanguage("mr", "मराठी", "Marathi", "देवनागरी", "₹१,००,०००", usesComplexIndicMetrics = true),
        SupportedLanguage("bn", "বাংলা", "Bengali", "বাংলা", "₹১,০০,০০০", usesComplexIndicMetrics = true),
        SupportedLanguage("ta", "தமிழ்", "Tamil", "தமிழ்", "₹1,00,000", usesComplexIndicMetrics = true),
        SupportedLanguage("te", "తెలుగు", "Telugu", "తెలుగు", "₹1,00,000", usesComplexIndicMetrics = true),
        SupportedLanguage("kn", "ಕನ್ನಡ", "Kannada", "ಕನ್ನಡ", "₹1,00,000", usesComplexIndicMetrics = true),
        SupportedLanguage("gu", "ગુજરાતી", "Gujarati", "ગુજરાતી", "₹૧,૦૦,૦૦૦", usesComplexIndicMetrics = true),
        SupportedLanguage("ml", "മലയാളം", "Malayalam", "മലയാളം", "₹1,00,000", usesComplexIndicMetrics = true),
        SupportedLanguage("es", "Español", "Spanish", "LATIN", "100.000,50 €"),
        SupportedLanguage("fr", "Français", "French", "LATIN", "100 000,50 €"),
        SupportedLanguage("de", "Deutsch", "German", "LATIN", "100.000,50 €"),
        SupportedLanguage("ja", "日本語", "Japanese", "CJK", "¥100,000"),
        SupportedLanguage("ar", "العربية", "Arabic", "RTL", "١٠٠٬٠٠٠", isRtl = true),
        SupportedLanguage("ur", "اردو", "Urdu", "RTL", "۱۰۰٬۰۰۰", usesComplexIndicMetrics = true, isRtl = true),
    )

    val allLanguages: List<SupportedLanguage> = activeLanguages + roadmapLanguages

    fun findByTag(tag: String): SupportedLanguage? {
        val base = normalizeTag(tag)
        return allLanguages.firstOrNull { it.tag == base }
    }

    fun resolveEffectiveTag(
        preferredTag: String,
        systemLocale: Locale = Locale.getDefault(),
    ): String {
        val candidate = if (preferredTag == "system" || preferredTag.isBlank()) {
            normalizeTag(systemLocale.language)
        } else {
            normalizeTag(preferredTag)
        }
        val active = activeLanguages.firstOrNull { it.tag == candidate }
        return active?.tag ?: "en"
    }

    fun resolveEffectiveNumeralMode(
        languageTag: String,
        preference: NumeralMode,
    ): NumeralMode {
        if (preference != NumeralMode.AUTO) return preference
        return findByTag(languageTag)?.defaultNumeralMode ?: NumeralMode.LATIN_WESTERN
    }

    fun usesComplexIndicMetrics(languageTag: String): Boolean =
        findByTag(languageTag)?.usesComplexIndicMetrics == true

    fun isRtl(languageTag: String): Boolean =
        findByTag(languageTag)?.isRtl == true

    fun normalizeTag(raw: String): String =
        raw.trim().lowercase(Locale.US).substringBefore('-').substringBefore('_')
}
