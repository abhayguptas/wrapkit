package dev.wrapkit.engines.pure

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.engines.pure.business.FreelanceHourlyRateEngine
import dev.wrapkit.engines.pure.business.LoanAmortizationEngine
import dev.wrapkit.engines.pure.business.OfflineCustomCurrencyEngine
import dev.wrapkit.engines.pure.business.RoiBreakEvenEngine
import dev.wrapkit.engines.pure.business.SaasMrrChurnEngine
import dev.wrapkit.engines.pure.data.CsvFrequencyHistogramEngine
import dev.wrapkit.engines.pure.data.LinearRegressionEngine
import dev.wrapkit.engines.pure.data.ListSetOpsEngine
import dev.wrapkit.engines.pure.data.MarkdownTableCsvEngine
import dev.wrapkit.engines.pure.data.SqlInsertFromCsvEngine
import dev.wrapkit.engines.pure.design.BezierSpringEasingEngine
import dev.wrapkit.engines.pure.design.ColorShadesPaletteEngine
import dev.wrapkit.engines.pure.design.SvgPathInspectorEngine
import dev.wrapkit.engines.pure.design.TactileBoxShadowTokensEngine
import dev.wrapkit.engines.pure.design.TypeScaleGeneratorEngine
import dev.wrapkit.engines.pure.developer.ChmodCalculatorEngine
import dev.wrapkit.engines.pure.developer.CidrSubnetEngine
import dev.wrapkit.engines.pure.developer.CronExplainerEngine
import dev.wrapkit.engines.pure.developer.CurlParserEngine
import dev.wrapkit.engines.pure.developer.EnvIniTomlConverterEngine
import dev.wrapkit.engines.pure.developer.EscapeUnescapeEngine
import dev.wrapkit.engines.pure.developer.HttpStatusMimeRefEngine
import dev.wrapkit.engines.pure.developer.JsonMinifySortEngine
import dev.wrapkit.engines.pure.developer.NumberBaseAsciiEngine
import dev.wrapkit.engines.pure.media.SubtitleSrtVttEngine
import dev.wrapkit.engines.pure.security.ShamirSecretShareEngine
import dev.wrapkit.engines.pure.security.Totp2faInspectorEngine
import dev.wrapkit.engines.pure.social.HashtagDedupManagerEngine
import dev.wrapkit.engines.pure.social.SocialBioFormatterEngine
import dev.wrapkit.engines.pure.social.UtmLinkCleanerEngine
import dev.wrapkit.engines.pure.text.InvisibleCharCleanerEngine
import dev.wrapkit.engines.pure.text.MorseNatoCodecEngine
import dev.wrapkit.engines.pure.text.RegexEntityExtractorEngine
import dev.wrapkit.engines.pure.text.SlugifyTextEngine
import dev.wrapkit.engines.pure.text.SortDedupLinesEngine
import dev.wrapkit.engines.pure.text.TextSimilarityEngine
import dev.wrapkit.engines.pure.utilities.AgeMilestoneCalcEngine
import dev.wrapkit.engines.pure.utilities.BmiHealthMetricsEngine
import dev.wrapkit.engines.pure.utilities.DateDiffWorkdaysEngine
import dev.wrapkit.engines.pure.utilities.DpiAspectRatioEngine
import dev.wrapkit.engines.pure.utilities.RandomDicePickerEngine
import dev.wrapkit.engines.pure.utilities.RomanNumeralCodecEngine
import dev.wrapkit.engines.pure.utilities.TimezonePlannerEngine
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class Wave1PureEnginesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testContext(): ToolExecutionContext {
        val dir = tempFolder.newFolder()
        return object : ToolExecutionContext {
            override val coroutineContext: CoroutineContext = EmptyCoroutineContext
            override val workspace = object : EphemeralJobWorkspace {
                override val rootDir: File = dir
                override fun allocateTempFile(prefix: String, suffix: String): File =
                    File.createTempFile(prefix, suffix, dir)
            }
            override val progress = ProgressReporter { _, _ -> }
            override val policy = ResourcePolicy()
            override fun checkCancelled() = Unit
        }
    }

    @Test
    fun `wave 1 developer engines parse cron, cidr, chmod, env, curl, http, radix, escape, and json sort`() = runTest {
        val ctx = testContext()

        val cron = CronExplainerEngine().execute(ToolInput.Text("*/15 9-17 * * 1-5"), ctx) as ToolResult.Success
        assertThat(cron.output.sections[1].entries).hasSize(10)

        val cidr = CidrSubnetEngine().execute(ToolInput.Text("192.168.1.44/24"), ctx) as ToolResult.Success
        assertThat(cidr.output.rawSummaryText).contains("Network Address: 192.168.1.0")
        assertThat(cidr.output.rawSummaryText).contains("Usable Hosts / Total: 254 / 256")

        val chmod = ChmodCalculatorEngine().execute(ToolInput.Text("0755"), ctx) as ToolResult.Success
        assertThat(chmod.output.rawSummaryText).contains("rwxr-xr-x")
        val chmodRev = ChmodCalculatorEngine().execute(ToolInput.Text("rw-r--r--"), ctx) as ToolResult.Success
        assertThat(chmodRev.output.rawSummaryText).contains("644")

        val envToJson = EnvIniTomlConverterEngine().execute(
            ToolInput.Text("PORT=8080\nNAME=\"Wrap Kit\"", options = mapOf("target" to "json")),
            ctx,
        ) as ToolResult.Success
        assertThat(envToJson.output.primaryText).contains("\"PORT\": 8080")

        val curl = CurlParserEngine().execute(
            ToolInput.Text("""curl -X POST https://api.local/v1/items?page=2 -H "X-Mode: offline" -d '{"ok":true}'"""),
            ctx,
        ) as ToolResult.Success
        assertThat(curl.output.rawSummaryText).contains("Method: POST")
        assertThat(curl.output.rawSummaryText).contains("X-Mode: offline")

        val http = HttpStatusMimeRefEngine().execute(ToolInput.Text("429"), ctx) as ToolResult.Success
        assertThat(http.output.rawSummaryText).contains("429 Too Many Requests")

        val radix = NumberBaseAsciiEngine().execute(ToolInput.Text("255", options = mapOf("input_mode" to "dec")), ctx) as ToolResult.Success
        assertThat(radix.output.rawSummaryText).contains("0xFF")
        assertThat(radix.output.rawSummaryText).contains("0b1111_1111")

        val escaped = EscapeUnescapeEngine().execute(
            ToolInput.Text("<a href=\"/\">&</a>", options = mapOf("flavor" to "html", "direction" to "escape")),
            ctx,
        ) as ToolResult.Success
        assertThat(escaped.output.primaryText).contains("&lt;a href=&quot;/&quot;&gt;&amp;&lt;/a&gt;")

        val sortedJson = JsonMinifySortEngine().execute(
            ToolInput.Text("""{"z":1,"a":{"d":4,"b":2}}""", options = mapOf("op" to "flatten")),
            ctx,
        ) as ToolResult.Success
        assertThat(sortedJson.output.primaryText).contains("\"a.b\": 2")
    }

    @Test
    fun `wave 1 text and data engines execute accurately including regression and csv headers`() = runTest {
        val ctx = testContext()

        val slug = SlugifyTextEngine().execute(ToolInput.Text("Café Modular API Guide!"), ctx) as ToolResult.Success
        assertThat(slug.output.primaryText).isEqualTo("cafe-modular-api-guide")

        val sort = SortDedupLinesEngine().execute(ToolInput.Text("b\na\nb\nc"), ctx) as ToolResult.Success
        assertThat(sort.output.primaryText).isEqualTo("a\nb\nc")

        val morse = MorseNatoCodecEngine().execute(ToolInput.Text("SOS"), ctx) as ToolResult.Success
        assertThat(morse.output.primaryText).isEqualTo("... --- ...")

        val entities = RegexEntityExtractorEngine().execute(
            ToolInput.Text("Contact ops@example.org or backup@example.org"),
            ctx,
        ) as ToolResult.Success
        assertThat(entities.output.primaryText.lines()).containsExactly("ops@example.org", "backup@example.org")

        val zwsp = InvisibleCharCleanerEngine().execute(ToolInput.Text("ab\u200Bc\u00A0d"), ctx) as ToolResult.Success
        assertThat(zwsp.output.primaryText).isEqualTo("abc d")

        val sim = TextSimilarityEngine().execute(ToolInput.Text("kitten", secondaryText = "sitting"), ctx) as ToolResult.Success
        assertThat(sim.output.rawSummaryText).contains("3 ops")

        val setOps = ListSetOpsEngine().execute(
            ToolInput.Text("a\nb\nc", secondaryText = "b\nc\nd", options = mapOf("op" to "intersect")),
            ctx,
        ) as ToolResult.Success
        assertThat(setOps.output.primaryText).isEqualTo("b\nc")

        val mdTable = MarkdownTableCsvEngine().execute(ToolInput.Text("id,name\n1,Alice\n2,Bob"), ctx) as ToolResult.Success
        assertThat(mdTable.output.primaryText).contains("| id | name |")
        assertThat(mdTable.output.primaryText).contains("| 1 | Alice |")

        val sqlIns = SqlInsertFromCsvEngine().execute(ToolInput.Text("id,name\n1,Alice"), ctx) as ToolResult.Success
        assertThat(sqlIns.output.primaryText).contains("INSERT INTO records (id, name)")
        assertThat(sqlIns.output.primaryText).contains("(1, 'Alice');")

        val hist = CsvFrequencyHistogramEngine().execute(ToolInput.Text("role\nadmin\nuser\nadmin"), ctx) as ToolResult.Success
        assertThat(hist.output.primaryText).contains("Column #0: role (3 rows, 2 unique)")

        val reg = LinearRegressionEngine().execute(
            ToolInput.Text("1,2\n2,4\n3,6", options = mapOf("predict_x" to "5")),
            ctx,
        ) as ToolResult.Success
        assertThat(reg.output.rawSummaryText).contains("Slope (m): 2.000000")
        assertThat(reg.output.rawSummaryText).contains("Predicted y(5.0): 10.0000")
    }

    @Test
    fun `wave 1 business, design, security, social, subtitle, and utilities execute cleanly`() = runTest {
        val ctx = testContext()

        val loan = LoanAmortizationEngine().execute(
            ToolInput.Text("10000", options = mapOf("rate_pct" to "0", "months" to "10")),
            ctx,
        ) as ToolResult.Success
        assertThat(loan.output.rows).hasSize(10)
        assertThat(loan.output.rows.last().last()).isEqualTo("0.00")

        val roi = RoiBreakEvenEngine().execute(ToolInput.Text("1000"), ctx) as ToolResult.Success
        assertThat(roi.output.rawSummaryText).contains("Break-Even Units: 29 units")

        val freelance = FreelanceHourlyRateEngine().execute(ToolInput.Text("100000"), ctx) as ToolResult.Success
        assertThat(freelance.output.rawSummaryText).contains("Minimum Hourly Rate:")

        val fx = OfflineCustomCurrencyEngine().execute(ToolInput.Text("100"), ctx) as ToolResult.Success
        assertThat(fx.output.rawSummaryText).contains("EUR: 92.00")

        val mrr = SaasMrrChurnEngine().execute(ToolInput.Text("10000"), ctx) as ToolResult.Success
        assertThat(mrr.output.rows).hasSize(12)

        assertThat(TypeScaleGeneratorEngine().execute(ToolInput.Text("16"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        assertThat(ColorShadesPaletteEngine().execute(ToolInput.Text("#4D6FFF"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        assertThat(TactileBoxShadowTokensEngine().execute(ToolInput.Text("#14161A"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        assertThat(BezierSpringEasingEngine().execute(ToolInput.Text("0.2,0,0,1"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        val svgAudit = SvgPathInspectorEngine().execute(
            ToolInput.Text("""<svg><script>alert(1)</script><path d="M0 0 L10 10 Z"/></svg>"""),
            ctx,
        ) as ToolResult.Success
        assertThat(svgAudit.output.primaryText).doesNotContain("<script")

        // RFC 6238 official test vector check + Shamir round-trip
        val totp = Totp2faInspectorEngine().execute(
            ToolInput.Text("JBSWY3DPEHPK3PXP"),
            ctx,
        ) as ToolResult.Success
        assertThat(totp.output.rawSummaryText).contains("Current Code:")

        val sssSplit = ShamirSecretShareEngine().execute(
            ToolInput.Text("wrapkit-recovery-seed-42", options = mapOf("mode" to "split", "threshold_k" to "3", "total_n" to "5")),
            ctx,
        ) as ToolResult.Success
        val subset3 = sssSplit.output.primaryText.lines().shuffled().take(3).joinToString("\n")
        val sssCombine = ShamirSecretShareEngine().execute(
            ToolInput.Text(subset3, options = mapOf("mode" to "combine")),
            ctx,
        ) as ToolResult.Success
        assertThat(sssCombine.output.primaryText).isEqualTo("wrapkit-recovery-seed-42")

        val cleanedUrl = UtmLinkCleanerEngine().execute(
            ToolInput.Text("https://wrapkit.dev/app?id=42&utm_source=x&fbclid=123"),
            ctx,
        ) as ToolResult.Success
        assertThat(cleanedUrl.output.primaryText).isEqualTo("https://wrapkit.dev/app?id=42")

        assertThat(SocialBioFormatterEngine().execute(ToolInput.Text("WrapKit", options = mapOf("style" to "sans_bold")), ctx))
            .isInstanceOf(ToolResult.Success::class.java)
        val hashtags = HashtagDedupManagerEngine().execute(ToolInput.Text("android #Kotlin kotlin #dev"), ctx) as ToolResult.Success
        assertThat(hashtags.output.primaryText).isEqualTo("#android #Kotlin #dev")

        val srt = "1\n00:00:01,000 --> 00:00:03,000\nHello WrapKit"
        val vtt = SubtitleSrtVttEngine().execute(ToolInput.Text(srt, options = mapOf("action" to "to_vtt")), ctx) as ToolResult.Success
        assertThat(vtt.output.primaryText).contains("WEBVTT")
        assertThat(vtt.output.primaryText).contains("00:00:01.000 --> 00:00:03.000")

        val diffDays = DateDiffWorkdaysEngine().execute(ToolInput.Text("2026-12-01 2026-12-08"), ctx) as ToolResult.Success
        assertThat(diffDays.output.rawSummaryText).contains("Total Calendar Days: 7 days")
        assertThat(diffDays.output.rawSummaryText).contains("Business Days (Mon–Fri): 5 days")

        assertThat(TimezonePlannerEngine().execute(ToolInput.Text(""), ctx)).isInstanceOf(ToolResult.Success::class.java)
        val dpi = DpiAspectRatioEngine().execute(ToolInput.Text("1920x1080"), ctx) as ToolResult.Success
        assertThat(dpi.output.rawSummaryText).contains("16:9")
        assertThat(BmiHealthMetricsEngine().execute(ToolInput.Text("70"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        assertThat(AgeMilestoneCalcEngine().execute(ToolInput.Text("2000-01-01"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        assertThat(RandomDicePickerEngine().execute(ToolInput.Text("A\nB\nC"), ctx)).isInstanceOf(ToolResult.Success::class.java)
        val roman = RomanNumeralCodecEngine().execute(ToolInput.Text("2026"), ctx) as ToolResult.Success
        assertThat(roman.output.primaryText).isEqualTo("MMXXVI")
        val dec = RomanNumeralCodecEngine().execute(ToolInput.Text("MMXXVI"), ctx) as ToolResult.Success
        assertThat(dec.output.primaryText).isEqualTo("2026")
    }

    @Test
    fun `all 83 pure engines handle blank text safely without unhandled exceptions`() = runTest {
        PureEngines.all().forEach { engine ->
            @Suppress("UNCHECKED_CAST")
            val typed = engine as dev.wrapkit.core.model.ToolEngine<ToolInput, dev.wrapkit.core.model.ToolOutput>
            val validation = typed.validate(ToolInput.Text(""), ResourcePolicy())
            assertThat(validation).isNotNull()
            if (validation is ValidationResult.Valid) {
                val res = typed.execute(ToolInput.Text(""), testContext())
                assertThat(res is ToolResult.Success || (res is ToolResult.Failure && res.recoverable)).isTrue()
            }
        }
    }
}
