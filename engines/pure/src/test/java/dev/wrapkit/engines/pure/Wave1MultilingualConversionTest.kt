package dev.wrapkit.engines.pure

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.catalog.ToolRegistry
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.engines.pure.business.LoanAmortizationEngine
import dev.wrapkit.engines.pure.business.TaxAndDiscountCalculatorEngine
import dev.wrapkit.engines.pure.security.TextRedactorEngine
import dev.wrapkit.engines.pure.text.SlugifyTextEngine
import dev.wrapkit.engines.pure.text.WordCounterEngine
import dev.wrapkit.engines.pure.utilities.DateDiffWorkdaysEngine
import dev.wrapkit.engines.pure.utilities.PercentageCalculatorEngine
import dev.wrapkit.engines.pure.utilities.RomanNumeralCodecEngine
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class Wave1MultilingualConversionTest {

    private fun testContext(tag: String = "hi", mode: NumeralMode = NumeralMode.LATIN_INDIAN): ToolExecutionContext {
        val dir = kotlin.io.path.createTempDirectory("wrapkit_i18n_test").toFile().apply { deleteOnExit() }
        return object : ToolExecutionContext {
            override val coroutineContext: CoroutineContext = EmptyCoroutineContext
            override val workspace = object : EphemeralJobWorkspace {
                override val rootDir: File = dir
                override fun allocateTempFile(prefix: String, suffix: String): File =
                    File.createTempFile(prefix, suffix, dir)
            }
            override val progress = ProgressReporter { _, _ -> }
            override val policy = ResourcePolicy()
            override val localeTag: String = tag
            override val numeralMode: NumeralMode = mode
            override fun checkCancelled() = Unit
        }
    }

    @Test
    fun `devanagari numerals and indian rupee formatting convert accurately across math and finance engines`() = runTest {
        val ctx = testContext("hi", NumeralMode.LATIN_INDIAN)

        val taxRes = TaxAndDiscountCalculatorEngine().execute(
            ToolInput.Text("₹१,२५,०००", options = mapOf("mode" to "exclusive", "tax_rate" to "१८", "currency" to "₹")),
            ctx,
        ) as ToolResult.Success
        assertThat(taxRes.output.rawSummaryText).contains("₹1,25,000.00")
        assertThat(taxRes.output.rawSummaryText).contains("₹1,47,500.00")

        val pctRes = PercentageCalculatorEngine().execute(
            ToolInput.Text("२००", options = mapOf("rate" to "१०")),
            ctx,
        ) as ToolResult.Success
        assertThat(pctRes.output.primaryText).contains("220.00")

        val emiRes = LoanAmortizationEngine().execute(
            ToolInput.Text("१०००००", options = mapOf("rate_pct" to "०", "months" to "१०")),
            ctx,
        ) as ToolResult.Success
        assertThat(emiRes.output.rows).hasSize(10)
        assertThat(emiRes.output.rows.first()[1]).isEqualTo("10000.00")

        val dateRes = DateDiffWorkdaysEngine().execute(
            ToolInput.Text("", options = mapOf("start_date" to "०१/१२/२०२६", "end_date" to "०८/१२/२०२६")),
            ctx,
        ) as ToolResult.Success
        assertThat(dateRes.output.rawSummaryText).contains("Total Calendar Days: 7 days")

        val romanRes = RomanNumeralCodecEngine().execute(ToolInput.Text("२०२६"), ctx) as ToolResult.Success
        assertThat(romanRes.output.primaryText).isEqualTo("MMXXVI")
    }

    @Test
    fun `devanagari slug transliteration, grapheme counting, and indian pii redaction work offline`() = runTest {
        val ctx = testContext("hi")

        val slug = SlugifyTextEngine().execute(ToolInput.Text("मेरा प्रोजेक्ट प्लान 2026"), ctx) as ToolResult.Success
        assertThat(slug.output.primaryText).isEqualTo("mera-projekt-plan-2026")

        val words = WordCounterEngine().execute(ToolInput.Text("नमस्ते भारत।"), ctx) as ToolResult.Success
        assertThat(words.output.metrics.first { it.label == "Words" }.value).isEqualTo("2")
        // Grapheme clusters preserve combined vowel matras instead of splitting raw UTF-16 code units
        assertThat(words.output.metrics.first { it.label == "Chars" }.value).isEqualTo("9")

        val redacted = TextRedactorEngine().execute(
            ToolInput.Text("Aadhaar 1234 5678 9012 and PAN ABCDE1234F"),
            ctx,
        ) as ToolResult.Success
        assertThat(redacted.output.primaryText).doesNotContain("1234 5678 9012")
        assertThat(redacted.output.primaryText).doesNotContain("ABCDE1234F")
        assertThat(redacted.output.primaryText).contains("[GOV_ID_REDACTED]")
    }

    @Test
    fun `tool registry resolves hindi devanagari, english, and hinglish phonetic queries across all 83 pure engines`() {
        val registry = ToolRegistry(PureEngines.all())

        val devanagariPassword = registry.search("पासवर्ड", languageTag = "hi")
        assertThat(devanagariPassword.map { it.id }).contains("password-generator")

        val hinglishPassword = registry.search("pasward", languageTag = "hi")
        assertThat(hinglishPassword.map { it.id }).contains("password-generator")

        val hinglishTax = registry.search("hisab gst", languageTag = "hi")
        assertThat(hinglishTax.map { it.id }).contains("tax-discount-calculator")

        val englishFromHindiUi = registry.search("JSON", languageTag = "hi")
        assertThat(englishFromHindiUi.first().id).isEqualTo("json-formatter")
    }
}
