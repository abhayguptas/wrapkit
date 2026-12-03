package dev.wrapkit.core.i18n

import java.text.Normalizer
import java.util.Locale

/**
 * Rule-based pure-JVM Indic (Devanagari) -> Latin transliterator and phonetic query folder.
 * Handles independent vowels, halant/virama conjunct suppression, nukta consonants,
 * anusvara/candrabindu/visarga, and Indic digits accurately offline without network calls.
 */
object IndicTransliterator {

    private val VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee",
        'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e",
        'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o",
        'ऍ' to "e",
    )

    private val MATRAS = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "ee",
        'ु' to "u", 'ू' to "oo", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o",
        'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e",
    )

    private val CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )

    private const val VIRAMA = '्'
    private const val NUKTA = '़'

    /**
     * Transliterates mixed English + Hindi Devanagari strings cleanly into readable Latin text
     * (e.g., `"मेरा प्रोजेक्ट प्लान 2026"` -> `"mera projekt plan 2026"`).
     */
    fun toLatin(input: String): String {
        if (input.isEmpty()) return input
        val normalized = LocaleNumberNormalizer.toAsciiDigits(Normalizer.normalize(input, Normalizer.Form.NFC))
        val out = StringBuilder(normalized.length * 2)
        var i = 0
        val n = normalized.length
        while (i < n) {
            val c = normalized[i]
            val next = if (i + 1 < n) normalized[i + 1] else '\u0000'
            when {
                c in VOWELS -> {
                    out.append(VOWELS.getValue(c))
                    i++
                }
                c in CONSONANTS -> {
                    // Check nukta immediately following base consonant
                    val baseRoman = if (next == NUKTA) {
                        i++
                        when (c) {
                            'क' -> "q"
                            'ख' -> "kh"
                            'ग' -> "gh"
                            'ज' -> "z"
                            'फ' -> "f"
                            'ड' -> "r"
                            'ढ' -> "rh"
                            else -> CONSONANTS.getValue(c)
                        }
                    } else {
                        CONSONANTS.getValue(c)
                    }
                    val after = if (i + 1 < n) normalized[i + 1] else '\u0000'
                    out.append(baseRoman)
                    when {
                        after == VIRAMA -> i += 2
                        after in MATRAS -> {
                            out.append(MATRAS.getValue(after))
                            i += 2
                        }
                        else -> {
                            // Suppress schwa at word end for natural Hinglish/Hindi slug readability
                            val isWordEnd = after == '\u0000' || after.isWhitespace() ||
                                after in charArrayOf('-', '_', '.', ',', '!', '?', '/', '|', ':', ';')
                            if (!isWordEnd) {
                                out.append('a')
                            }
                            i++
                        }
                    }
                }
                c in MATRAS -> {
                    out.append(MATRAS.getValue(c))
                    i++
                }
                c == 'ं' -> {
                    out.append('n')
                    i++
                }
                c == 'ँ' -> {
                    out.append('n')
                    i++
                }
                c == 'ः' -> {
                    out.append('h')
                    i++
                }
                c == VIRAMA || c == NUKTA || c == '।'|| c == '॥' -> i++
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /**
     * Produces a lowercased, diacritic-stripped, transliterated & phonetically folded token string
     * so search works fluidly across English, Hindi Devanagari, and Hinglish spellings.
     */
    fun foldForSearch(input: String): String {
        val latin = toLatin(input).lowercase(Locale.US)
        val nfd = Normalizer.normalize(latin, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return nfd
            .replace("ph", "f")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("aa", "a")
            .replace('w', 'v')
            .trim()
    }

    /**
     * Extracts a phonetic consonant skeleton collapsing vowels and doubled letters
     * (`"पासवर्ड"` and `"password"` both reduce cleanly to `"psvrd"`).
     */
    fun consonantSkeleton(input: String): String {
        val folded = foldForSearch(input)
        val out = StringBuilder(folded.length)
        var prev = '\u0000'
        for (ch in folded) {
            if (ch !in charArrayOf('a', 'e', 'i', 'o', 'u') && ch.isLetterOrDigit() && ch != prev) {
                out.append(ch)
                prev = ch
            }
        }
        return out.toString()
    }
}
