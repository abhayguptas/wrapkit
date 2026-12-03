package dev.wrapkit.core.i18n

import dev.wrapkit.core.model.NumeralMode
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure-JVM interpreter and formatter for Unicode multi-script digits (Devanagari, Indic, Arabic-Indic),
 * Indian Lakhs/Crores grouping (`##,##,##0.00`), regional date strings, and localized displays.
 */
object LocaleNumberNormalizer {

    private val DEVANAGARI_DIGITS = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')

    private val EUROPEAN_COMMA_LOCALE_TAGS = setOf("es", "fr", "de")

    /**
     * Converts any Unicode decimal digit (Devanagari ०–९, Bengali ০–৯, Tamil, Telugu, Gujarati,
     * Kannada, Malayalam, Gurmukhi, Eastern Arabic-Indic ٠–٩ / ۰–۹) into ASCII '0'..'9'.
     */
    fun toAsciiDigits(input: String): String {
        if (input.isEmpty()) return input
        var changed = false
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch in '0'..'9' -> sb.append(ch)
                ch == '٬' -> {
                    changed = true // Arabic thousands separator
                }
                ch == '٫' -> {
                    sb.append('.')
                    changed = true
                }
                Character.getType(ch) == Character.DECIMAL_DIGIT_NUMBER.toInt() -> {
                    val v = Character.getNumericValue(ch)
                    if (v in 0..9) {
                        sb.append(('0'.code + v).toChar())
                        changed = true
                    } else {
                        sb.append(ch)
                    }
                }
                else -> sb.append(ch)
            }
        }
        return if (changed) sb.toString() else input
    }

    /**
     * Normalizes localized user numeric strings (`१,२५,०००.५०`, `₹ 12,50,000`, `-1.250,50`)
     * into a canonical ASCII numeric string parseable by `BigDecimal` / `Double`.
     */
    fun normalizeNumericString(raw: String, localeTag: String = "en"): String {
        val ascii = toAsciiDigits(raw).trim()
            .replace("\u00A0", "")
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("¥", "")
            .replace(Regex("(?i)^(?:inr|usd|eur|gbp|rs\\.?)[\\s]*"), "")
            .trim()
        if (ascii.isEmpty()) return ""

        val baseLocale = LanguageCatalog.normalizeTag(localeTag)
        val hasComma = ',' in ascii
        val hasDot = '.' in ascii

        val cleaned = when {
            hasComma && hasDot -> {
                val lastComma = ascii.lastIndexOf(',')
                val lastDot = ascii.lastIndexOf('.')
                if (lastComma > lastDot) {
                    ascii.replace(".", "").replace(',', '.')
                } else {
                    ascii.replace(",", "")
                }
            }
            hasComma && !hasDot -> {
                val parts = ascii.split(',')
                val treatSingleCommaAsDecimal = baseLocale in EUROPEAN_COMMA_LOCALE_TAGS &&
                    parts.size == 2 &&
                    parts[1].length in 1..2
                if (treatSingleCommaAsDecimal) {
                    ascii.replace(',', '.')
                } else {
                    ascii.replace(",", "")
                }
            }
            else -> ascii
        }
        return cleaned.replace(Regex("""[\s_]"""), "")
    }

    fun parseBigDecimal(raw: String, localeTag: String = "en"): BigDecimal? {
        val normalized = normalizeNumericString(raw, localeTag)
        if (normalized.isEmpty()) return null
        return normalized.toBigDecimalOrNull()
    }

    fun parseDouble(raw: String, localeTag: String = "en"): Double? =
        parseBigDecimal(raw, localeTag)?.toDouble()

    /**
     * Parses `YYYY-MM-DD`, `DD/MM/YYYY`, `DD-MM-YYYY`, `DD.MM.YYYY` (including Devanagari digits).
     */
    fun parseFlexibleDate(raw: String): LocalDate? {
        val ascii = toAsciiDigits(raw).trim()
        if (ascii.isEmpty()) return null
        val formatters = listOf(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/yyyy", Locale.US),
            DateTimeFormatter.ofPattern("d-M-yyyy", Locale.US),
            DateTimeFormatter.ofPattern("d.M.yyyy", Locale.US),
            DateTimeFormatter.ofPattern("yyyy/M/d", Locale.US),
        )
        for (fmt in formatters) {
            val parsed = runCatching { LocalDate.parse(ascii, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    /**
     * Formats a `BigDecimal` cleanly using Western (`#,##0.00`), Indian (`##,##,##0.00`),
     * or Native Devanagari script digits (`१,२३,४५६.७८`).
     */
    fun formatNumber(
        value: BigDecimal,
        decimals: Int = 2,
        languageTag: String = "en",
        mode: NumeralMode = NumeralMode.AUTO,
    ): String {
        val effectiveMode = LanguageCatalog.resolveEffectiveNumeralMode(languageTag, mode)
        val scaled = value.setScale(decimals, RoundingMode.HALF_UP)
        val negative = scaled.signum() < 0
        val plain = scaled.abs().toPlainString()
        val dotIdx = plain.indexOf('.')
        val intPart = if (dotIdx >= 0) plain.substring(0, dotIdx) else plain
        val fracPart = if (dotIdx >= 0) plain.substring(dotIdx) else ""

        val groupedInt = when (effectiveMode) {
            NumeralMode.LATIN_INDIAN, NumeralMode.NATIVE_SCRIPT -> groupIndian(intPart)
            NumeralMode.LATIN_WESTERN, NumeralMode.AUTO -> groupWestern(intPart)
        }
        val signPrefix = if (negative) "-" else ""
        val combined = "$signPrefix$groupedInt$fracPart"
        return if (effectiveMode == NumeralMode.NATIVE_SCRIPT && LanguageCatalog.normalizeTag(languageTag) == "hi") {
            toDevanagariDigits(combined)
        } else {
            combined
        }
    }

    fun formatMoney(
        value: BigDecimal,
        currencySymbol: String,
        languageTag: String = "en",
        mode: NumeralMode = NumeralMode.AUTO,
    ): String {
        val effectiveMode = if (currencySymbol == "₹" && mode == NumeralMode.AUTO) {
            NumeralMode.LATIN_INDIAN
        } else {
            mode
        }
        return "$currencySymbol${formatNumber(value, 2, languageTag, effectiveMode)}"
    }

    /**
     * Returns an optional human-readable Lakh / Crore annotation when magnitude >= 1,00,000.
     */
    fun formatIndianShortScale(value: BigDecimal, languageTag: String = "en"): String? {
        val absVal = value.abs()
        val isHindi = LanguageCatalog.normalizeTag(languageTag) == "hi"
        val crore = BigDecimal("10000000")
        val lakh = BigDecimal("100000")
        return when {
            absVal >= crore -> {
                val n = value.divide(crore, 2, RoundingMode.HALF_UP).toPlainString()
                if (isHindi) "$n करोड़" else "$n Crore"
            }
            absVal >= lakh -> {
                val n = value.divide(lakh, 2, RoundingMode.HALF_UP).toPlainString()
                if (isHindi) "$n लाख" else "$n Lakh"
            }
            else -> null
        }
    }

    fun localizeDigits(asciiText: String, languageTag: String, mode: NumeralMode): String {
        val effectiveMode = LanguageCatalog.resolveEffectiveNumeralMode(languageTag, mode)
        if (effectiveMode == NumeralMode.NATIVE_SCRIPT && LanguageCatalog.normalizeTag(languageTag) == "hi") {
            return toDevanagariDigits(asciiText)
        }
        return asciiText
    }

    fun toDevanagariDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(DEVANAGARI_DIGITS[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun groupWestern(digits: String): String {
        if (digits.length <= 3) return digits
        val sb = StringBuilder(digits.length + digits.length / 3)
        var count = 0
        for (i in digits.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) sb.append(',')
            sb.append(digits[i])
            count++
        }
        return sb.reverse().toString()
    }

    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val prefix = digits.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in prefix.length - 1 downTo 0) {
            if (count > 0 && count % 2 == 0) sb.append(',')
            sb.append(prefix[i])
            count++
        }
        return "${sb.reverse()},$lastThree"
    }
}
