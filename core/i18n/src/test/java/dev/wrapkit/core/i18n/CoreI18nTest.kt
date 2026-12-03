package dev.wrapkit.core.i18n

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.NumeralMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class CoreI18nTest {

    @Test
    fun `en and hi UI catalogs have 100 percent key, plural, category, subGroup, and placeholder parity`() {
        val enUi = WrapKitStrings.loadUiRaw("en")
        val hiUi = WrapKitStrings.loadUiRaw("hi")

        assertThat(enUi.strings).isNotEmpty()
        assertThat(hiUi.strings.keys).containsExactlyElementsIn(enUi.strings.keys)
        assertThat(hiUi.categories.keys).containsExactlyElementsIn(enUi.categories.keys)
        assertThat(hiUi.subGroups.keys).containsExactlyElementsIn(enUi.subGroups.keys)
        assertThat(hiUi.sortOrders.keys).containsExactlyElementsIn(enUi.sortOrders.keys)
        assertThat(hiUi.fileTypes.keys).containsExactlyElementsIn(enUi.fileTypes.keys)
        assertThat(hiUi.plurals.keys).containsExactlyElementsIn(enUi.plurals.keys)

        val placeholderRegex = Regex("\\{\\d+\\}")
        enUi.strings.forEach { (key, enVal) ->
            val hiVal = hiUi.strings.getValue(key)
            assertThat(hiVal.trim()).isNotEmpty()
            val enPlaceholders = placeholderRegex.findAll(enVal).map { it.value }.toSet()
            val hiPlaceholders = placeholderRegex.findAll(hiVal).map { it.value }.toSet()
            assertThat(hiPlaceholders).isEqualTo(enPlaceholders)
        }

        // Bottom nav tab titles must stay compact to prevent crowding on 360dp devices
        listOf("nav.home", "nav.tools", "nav.recent", "nav.settings").forEach { tabKey ->
            assertThat(hiUi.strings.getValue(tabKey).length).isAtMost(14)
        }
    }

    @Test
    fun `all 139 tools have full EN and HI translations and preserve glossary technical anchors`() {
        val enTools = WrapKitStrings.loadToolsRaw("en")
        val hiTools = WrapKitStrings.loadToolsRaw("hi")

        assertThat(enTools).hasSize(139)
        assertThat(hiTools.keys).containsExactlyElementsIn(enTools.keys)

        val glossaryJson = WrapKitStrings::class.java.getResourceAsStream("/i18n/glossary.json")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val anchors = Json.parseToJsonElement(glossaryJson).jsonObject["protected_anchors"]!!
            .jsonArray.map { it.jsonPrimitive.content }

        enTools.forEach { (id, enEntry) ->
            val hiEntry = hiTools.getValue(id)
            assertThat(hiEntry.title.trim()).isNotEmpty()
            assertThat(hiEntry.subtitle.trim()).isNotEmpty()
            assertThat(hiEntry.options.keys).containsExactlyElementsIn(enEntry.options.keys)

            enEntry.options.forEach { (optKey, enOpt) ->
                val hiOpt = hiEntry.options.getValue(optKey)
                assertThat(hiOpt.label.trim()).isNotEmpty()
                assertThat(hiOpt.choices.keys).containsExactlyElementsIn(enOpt.choices.keys)
            }

            // Key technical identifiers like PDF, JSON, AES-256-GCM, SHA-256 should remain anchored in title
            anchors.filter { it.length >= 3 && enEntry.title.contains(it) }.forEach { anchor ->
                if (anchor in setOf("PDF", "JSON", "CSV", "XML", "YAML", "ZIP", "SVG", "AES-256-GCM", "SHA-256", "JWT", "RE2/J")) {
                    assertThat(hiEntry.title).contains(anchor)
                }
            }
        }
    }

    @Test
    fun `locale number normalizer handles devanagari, arabic-indic, indian grouping, and flexible dates`() {
        assertThat(LocaleNumberNormalizer.parseBigDecimal("₹१,२५,०००.५०", "hi"))
            .isEqualTo(BigDecimal("125000.50"))
        assertThat(LocaleNumberNormalizer.parseBigDecimal("١٢٣٤٫٧٥", "ar"))
            .isEqualTo(BigDecimal("1234.75"))
        assertThat(LocaleNumberNormalizer.parseBigDecimal("1.250,50 €", "de"))
            .isEqualTo(BigDecimal("1250.50"))

        val valLarge = BigDecimal("1250000.75")
        assertThat(LocaleNumberNormalizer.formatNumber(valLarge, 2, "hi", NumeralMode.LATIN_INDIAN))
            .isEqualTo("12,50,000.75")
        assertThat(LocaleNumberNormalizer.formatNumber(valLarge, 2, "hi", NumeralMode.NATIVE_SCRIPT))
            .isEqualTo("१२,५०,०००.७५")
        assertThat(LocaleNumberNormalizer.formatNumber(valLarge, 2, "en", NumeralMode.LATIN_WESTERN))
            .isEqualTo("1,250,000.75")
        assertThat(LocaleNumberNormalizer.formatIndianShortScale(valLarge, "hi"))
            .isEqualTo("12.50 लाख")

        val date = LocaleNumberNormalizer.parseFlexibleDate("०३/१२/२०२६")
        assertThat(date.toString()).isEqualTo("2026-12-03")
    }

    @Test
    fun `indic transliterator converts devanagari cleanly and supports hinglish search folding`() {
        assertThat(IndicTransliterator.toLatin("मेरा प्रोजेक्ट प्लान 2026"))
            .isEqualTo("mera projekt plan 2026")
        assertThat(IndicTransliterator.toLatin("फ़ाइल नाम"))
            .isEqualTo("fail nam")
        assertThat(IndicTransliterator.foldForSearch("पासवर्ड"))
            .isEqualTo("pasavard")
        assertThat(IndicTransliterator.consonantSkeleton("पासवर्ड"))
            .isEqualTo(IndicTransliterator.consonantSkeleton("password"))
        assertThat(LanguageCatalog.resolveEffectiveTag("hi-IN"))
            .isEqualTo("hi")
        assertThat(LanguageCatalog.resolveEffectiveTag("system", Locale.forLanguageTag("hi-IN")))
            .isEqualTo("hi")
        assertThat(LanguageCatalog.resolveEffectiveTag("system", Locale.US))
            .isEqualTo("en")
    }

    @Test
    fun `bidi isolate wraps embedded technical latin tokens inside hindi templates`() {
        val hi = WrapKitStrings.forTag("hi")
        val msg = hi.text("tools.filter_cat_placeholder", "JSON")
        assertThat(msg).contains("\u2068JSON\u2069")
        assertThat(hi.plural("tools.used_times", 1L)).contains("1")
        assertThat(hi.plural("tools.used_times", 4L)).contains("4")
    }
}
