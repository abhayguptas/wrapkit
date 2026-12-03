package dev.wrapkit.engines.pure

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.catalog.ToolRegistry
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.engines.pure.business.CompoundInterestEngine
import dev.wrapkit.engines.pure.business.MarginMarkupCalculatorEngine
import dev.wrapkit.engines.pure.business.SplitBillAndTipEngine
import dev.wrapkit.engines.pure.business.TaxAndDiscountCalculatorEngine
import dev.wrapkit.engines.pure.data.CsvCleanerEngine
import dev.wrapkit.engines.pure.data.CsvToJsonEngine
import dev.wrapkit.engines.pure.data.CsvViewerEngine
import dev.wrapkit.engines.pure.data.DataStatsEngine
import dev.wrapkit.engines.pure.data.JsonToCsvEngine
import dev.wrapkit.engines.pure.design.ColorAndContrastEngine
import dev.wrapkit.engines.pure.design.CssGradientEngine
import dev.wrapkit.engines.pure.design.SvgSanitizerEngine
import dev.wrapkit.engines.pure.developer.Base64CodecEngine
import dev.wrapkit.engines.pure.developer.HashGeneratorEngine
import dev.wrapkit.engines.pure.developer.JsonDiffEngine
import dev.wrapkit.engines.pure.developer.JsonFormatterEngine
import dev.wrapkit.engines.pure.developer.JwtInspectorEngine
import dev.wrapkit.engines.pure.developer.RegexTesterEngine
import dev.wrapkit.engines.pure.developer.SqlFormatterEngine
import dev.wrapkit.engines.pure.developer.UuidGeneratorEngine
import dev.wrapkit.engines.pure.developer.XmlFormatterEngine
import dev.wrapkit.engines.pure.developer.YamlJsonEngine
import dev.wrapkit.engines.pure.security.AesTextCipherEngine
import dev.wrapkit.engines.pure.security.PassphraseGeneratorEngine
import dev.wrapkit.engines.pure.security.PasswordGeneratorEngine
import dev.wrapkit.engines.pure.security.PasswordStrengthEngine
import dev.wrapkit.engines.pure.security.TextRedactorEngine
import dev.wrapkit.engines.pure.text.CaseConverterEngine
import dev.wrapkit.engines.pure.text.FindAndReplaceEngine
import dev.wrapkit.engines.pure.text.MarkdownPreviewEngine
import dev.wrapkit.engines.pure.text.TextDiffEngine
import dev.wrapkit.engines.pure.text.WordCounterEngine
import dev.wrapkit.engines.pure.utilities.PercentageCalculatorEngine
import dev.wrapkit.engines.pure.utilities.QrCodeGeneratorEngine
import dev.wrapkit.engines.pure.utilities.UnitConverterEngine
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class PureEnginesTest {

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
    fun `registry deduplicates all 83 pure engines cleanly`() {
        val registry = ToolRegistry(PureEngines.all())
        assertThat(registry.definitions).hasSize(83)
        assertThat(registry.definitions.map { it.id }.toSet()).hasSize(83)
        registry.definitions.forEach { def ->
            assertThat(registry.getEngine(def.id)).isNotNull()
        }
    }

    @Test
    fun `word counter and case converter produce accurate results`() = runTest {
        val ctx = testContext()
        val wc = WordCounterEngine().execute(ToolInput.Text("Hello brave new world. Hello!"), ctx)
        val out = (wc as ToolResult.Success).output
        assertThat(out.primaryText).contains("Words: 5")
        assertThat(out.primaryText).contains("Unique words: 4")

        val cc = CaseConverterEngine().execute(
            ToolInput.Text("hello_world example", options = mapOf("mode" to "camel")),
            ctx,
        )
        assertThat((cc as ToolResult.Success).output.primaryText).isEqualTo("helloWorldExample")
    }

    @Test
    fun `markdown preview blocks scripts and remote images`() = runTest {
        val md = "# Title\n<script>alert(1)</script>\n![Alt](https://tracker.evil/pixel.png)"
        val res = MarkdownPreviewEngine().execute(ToolInput.Text(md), testContext())
        val out = (res as ToolResult.Success).output
        assertThat(out.primaryText).doesNotContain("<script")
        assertThat(out.primaryText).contains("Blocked remote image")
        assertThat(out.warnings).isNotEmpty()
    }

    @Test
    fun `json formatter, base64, uuid v7, hash, and regex tester behave accurately`() = runTest {
        val ctx = testContext()
        val jsonRes = JsonFormatterEngine().execute(ToolInput.Text("""{"a":1,"b":[2,3]}"""), ctx)
        assertThat((jsonRes as ToolResult.Success).output.primaryText).contains("\n  \"a\": 1")

        val b64Enc = Base64CodecEngine().execute(ToolInput.Text("WrapKit"), ctx)
        val encoded = (b64Enc as ToolResult.Success).output.primaryText
        assertThat(encoded).isEqualTo("V3JhcEtpdA==")
        val b64Dec = Base64CodecEngine().execute(
            ToolInput.Text(encoded, options = mapOf("direction" to "decode")),
            ctx,
        )
        assertThat((b64Dec as ToolResult.Success).output.primaryText).isEqualTo("WrapKit")

        val uuidRes = UuidGeneratorEngine().execute(
            ToolInput.Text("", options = mapOf("version" to "v7", "count" to "3")),
            ctx,
        )
        val uuids = (uuidRes as ToolResult.Success).output.primaryText.lines()
        assertThat(uuids).hasSize(3)
        uuids.forEach { assertThat(it).matches("^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$") }

        val hashRes = HashGeneratorEngine().execute(ToolInput.Text("abc"), ctx)
        assertThat((hashRes as ToolResult.Success).output.primaryText)
            .contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")

        val regexRes = RegexTesterEngine().execute(
            ToolInput.Text("aaaaaaaaaaaaaaaaaaaaaaaaa!", options = mapOf("pattern" to "(a+)+$")),
            ctx,
        )
        assertThat((regexRes as ToolResult.Success).output.primaryText).contains("Matches found: 0")
    }

    @Test
    fun `password, passphrase, and text redactor operate securely`() = runTest {
        val ctx = testContext()
        val pw = PasswordGeneratorEngine().execute(
            ToolInput.Text("", options = mapOf("length" to "24", "count" to "2")),
            ctx,
        )
        assertThat((pw as ToolResult.Success).output.primaryText.lines()).hasSize(2)
        assertThat(pw.output.primaryText.lines().first()).hasLength(24)

        val phrase = PassphraseGeneratorEngine().execute(
            ToolInput.Text("", options = mapOf("words" to "4", "addDigit" to "false")),
            ctx,
        )
        assertThat((phrase as ToolResult.Success).output.primaryText.lines().first().split('-')).hasSize(4)

        val redacted = TextRedactorEngine().execute(
            ToolInput.Text("Email alice@example.com or IP 192.168.1.10"),
            ctx,
        )
        val outText = (redacted as ToolResult.Success).output.primaryText
        assertThat(outText).doesNotContain("alice@example.com")
        assertThat(outText).doesNotContain("192.168.1.10")
        assertThat(outText).contains("[EMAIL_REDACTED]")
    }

    @Test
    fun `csv viewer and cleaner parse quoted fields and deduplicate cleanly`() = runTest {
        val ctx = testContext()
        val csv = "name,score\n\"Alice, A.\",95\n\"Alice, A.\",95\nBob,80\n"
        val table = (CsvViewerEngine().execute(ToolInput.Text(csv), ctx) as ToolResult.Success).output
        assertThat(table.headers).containsExactly("name", "score").inOrder()
        assertThat(table.rows).hasSize(3)
        assertThat(table.columnProfiles[1].inferredType).isEqualTo("Integer")

        val cleaned = (CsvCleanerEngine().execute(ToolInput.Text(csv), ctx) as ToolResult.Success).output
        assertThat(cleaned.primaryText.lines()).hasSize(3)
    }

    @Test
    fun `unit converter, bigdecimal percentage calculator, and qr generator succeed`() = runTest {
        val ctx = testContext()
        val unitRes = UnitConverterEngine().execute(
            ToolInput.Text("1", options = mapOf("dimension" to "length", "fromUnit" to "km")),
            ctx,
        )
        assertThat((unitRes as ToolResult.Success).output.primaryText).contains("m: 1000")

        val pctRes = PercentageCalculatorEngine().execute(
            ToolInput.Text("100.00", options = mapOf("rate" to "18")),
            ctx,
        )
        assertThat((pctRes as ToolResult.Success).output.primaryText).contains("118.00")

        val qrEngine = QrCodeGeneratorEngine()
        assertThat(qrEngine.validate(ToolInput.Text("https://wrapkit.invalid"), ResourcePolicy()))
            .isEqualTo(ValidationResult.Valid)
        val qrRes = qrEngine.execute(
            ToolInput.Text("wrapkit://offline", options = mapOf("sizePx" to "256")),
            ctx,
        )
        val qrOut = (qrRes as ToolResult.Success).output
        assertThat(qrOut.artifact.file.exists()).isTrue()
        assertThat(qrOut.artifact.byteSize).isGreaterThan(100L)
        val pngMagic = qrOut.artifact.file.readBytes().take(4)
        assertThat(pngMagic).containsExactly(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte()).inOrder()
    }

    @Test
    fun `business bigdecimal engines compute exact totals without float drift`() = runTest {
        val ctx = testContext()
        val taxInc = TaxAndDiscountCalculatorEngine().execute(
            ToolInput.Text("118.00", options = mapOf("mode" to "inclusive", "tax_rate" to "18", "currency" to "$")),
            ctx,
        ) as ToolResult.Success
        assertThat(taxInc.output.rawSummaryText).contains("$100.00")
        assertThat(taxInc.output.rawSummaryText).contains("$18.00")

        val margin = MarginMarkupCalculatorEngine().execute(
            ToolInput.Text("60", options = mapOf("sell_price" to "100", "currency" to "$")),
            ctx,
        ) as ToolResult.Success
        assertThat(margin.output.rawSummaryText).contains("40.00%")
        assertThat(margin.output.rawSummaryText).contains("66.67%")

        val compound = CompoundInterestEngine().execute(
            ToolInput.Text("1000", options = mapOf("rate" to "12", "years" to "1", "monthly_add" to "0")),
            ctx,
        ) as ToolResult.Success
        assertThat(compound.output.metrics.first().value).contains("$1,126.83")

        val split = SplitBillAndTipEngine().execute(
            ToolInput.Text("100.00", options = mapOf("people" to "3", "tip_pct" to "0", "tax_pct" to "0")),
            ctx,
        ) as ToolResult.Success
        assertThat(split.output.rawSummaryText).contains("1 Person(s): $33.34")
        assertThat(split.output.rawSummaryText).contains("2 Person(s): $33.33")
    }

    @Test
    fun `design tools compute wcag contrast, css gradient, and strip dangerous svg vectors`() = runTest {
        val ctx = testContext()
        val contrast = ColorAndContrastEngine().execute(ToolInput.Text("#000000 vs #FFFFFF"), ctx) as ToolResult.Success
        assertThat(contrast.output.rawSummaryText).contains("21.00:1")
        assertThat(contrast.output.rawSummaryText).contains("AAA Normal Text (>= 7.0:1): PASS")

        val grad = CssGradientEngine().execute(
            ToolInput.Text("#FFD84D, #4D6FFF", options = mapOf("angle" to "90")),
            ctx,
        ) as ToolResult.Success
        assertThat(grad.output.primaryText).contains("linear-gradient(90deg, #FFD84D, #4D6FFF)")
        assertThat(grad.output.primaryText).contains("Brush.linearGradient")

        val dirtySvg = """<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script><rect onclick="evil()" href="javascript:alert(2)" width="10" height="10"/></svg>"""
        val cleanSvg = SvgSanitizerEngine().execute(ToolInput.Text(dirtySvg), ctx) as ToolResult.Success
        assertThat(cleanSvg.output.primaryText).doesNotContain("<script")
        assertThat(cleanSvg.output.primaryText).doesNotContain("onclick")
        assertThat(cleanSvg.output.primaryText).doesNotContain("javascript:")
    }

    @Test
    fun `developer diff, jwt hmac, xml xxe defense, sql, yaml, data conversion, and cipher work cleanly`() = runTest {
        val ctx = testContext()

        val jDiff = JsonDiffEngine().execute(
            ToolInput.Text("""{"b":2,"a":1}""", secondaryText = """{"a":1,"b":3,"c":4}"""),
            ctx,
        ) as ToolResult.Success
        assertThat(jDiff.output.primaryText).contains("~ CHANGED $.b")
        assertThat(jDiff.output.primaryText).contains("+ ADDED   $.c")

        val tDiff = TextDiffEngine().execute(
            ToolInput.Text("alpha\nbeta", secondaryText = "alpha\ngamma"),
            ctx,
        ) as ToolResult.Success
        assertThat(tDiff.output.primaryText).contains("- beta")
        assertThat(tDiff.output.primaryText).contains("+ gamma")

        val fr = FindAndReplaceEngine().execute(
            ToolInput.Text("order-123 order-456", options = mapOf("find_pattern" to "order-(\\d+)", "replace_with" to "#$1")),
            ctx,
        ) as ToolResult.Success
        assertThat(fr.output.primaryText).isEqualTo("#123 #456")

        // HS256 JWT generated with secret "wrapkit-secret"
        val headerB64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payloadB64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("""{"sub":"local","exp":4102444800}""".toByteArray())
        val mac = javax.crypto.Mac.getInstance("HmacSHA256").apply {
            init(javax.crypto.spec.SecretKeySpec("wrapkit-secret".toByteArray(), "HmacSHA256"))
        }
        val sigB64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal("$headerB64.$payloadB64".toByteArray()))
        val jwt = "$headerB64.$payloadB64.$sigB64"
        val jwtValid = JwtInspectorEngine().execute(
            ToolInput.Text(jwt, options = mapOf("hmac_secret" to "wrapkit-secret")),
            ctx,
        ) as ToolResult.Success
        assertThat(jwtValid.output.rawSummaryText).contains("VALID (HS256 signature verified)")
        val jwtInvalid = JwtInspectorEngine().execute(
            ToolInput.Text(jwt, options = mapOf("hmac_secret" to "wrong")),
            ctx,
        ) as ToolResult.Success
        assertThat(jwtInvalid.output.rawSummaryText).contains("INVALID (HS256 signature mismatch)")

        val xxeAttempt = """<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><root>&xxe;</root>"""
        val xmlFail = XmlFormatterEngine().execute(ToolInput.Text(xxeAttempt), ctx)
        assertThat(xmlFail).isInstanceOf(ToolResult.Failure::class.java)

        val sql = SqlFormatterEngine().execute(
            ToolInput.Text("select a, b from users where id = 1 and status = 'select'"),
            ctx,
        ) as ToolResult.Success
        assertThat(sql.output.primaryText).contains("SELECT a,\n  b\nFROM users\nWHERE id = 1")
        assertThat(sql.output.primaryText).contains("'select'")

        val jsonToYaml = YamlJsonEngine().execute(
            ToolInput.Text("""{"app":"WrapKit","offline":true,"ports":[1,2]}"""),
            ctx,
        ) as ToolResult.Success
        assertThat(jsonToYaml.output.primaryText).contains("app: WrapKit")
        val yamlToJson = YamlJsonEngine().execute(ToolInput.Text(jsonToYaml.output.primaryText), ctx) as ToolResult.Success
        assertThat(yamlToJson.output.primaryText).contains("\"offline\": true")

        val csvTable = JsonToCsvEngine().execute(
            ToolInput.Text("""[{"name":"Alice","age":30},{"name":"Bob","age":25}]"""),
            ctx,
        ) as ToolResult.Success
        assertThat(csvTable.output.headers).containsExactly("name", "age").inOrder()
        assertThat(csvTable.output.rows).hasSize(2)

        val csvToJson = CsvToJsonEngine().execute(ToolInput.Text(csvTable.output.exportedCsvText!!), ctx) as ToolResult.Success
        assertThat(csvToJson.output.primaryText).contains("\"age\": 30")

        val stats = DataStatsEngine().execute(ToolInput.Text("10, 20, 20, 40, 50"), ctx) as ToolResult.Success
        assertThat(stats.output.rawSummaryText).contains("Mean (Avg): 28")
        assertThat(stats.output.rawSummaryText).contains("Median (Q2): 20")

        val strength = PasswordStrengthEngine().execute(ToolInput.Text("password1999"), ctx) as ToolResult.Success
        assertThat(strength.output.rawSummaryText).contains("WEAK")

        val encrypted = AesTextCipherEngine().execute(
            ToolInput.Text("Top secret note", options = mapOf("mode" to "encrypt", "passphrase" to "strong-pass")),
            ctx,
        ) as ToolResult.Success
        val decrypted = AesTextCipherEngine().execute(
            ToolInput.Text(encrypted.output.primaryText, options = mapOf("mode" to "decrypt", "passphrase" to "strong-pass")),
            ctx,
        ) as ToolResult.Success
        assertThat(decrypted.output.primaryText).isEqualTo("Top secret note")
        val badPass = AesTextCipherEngine().execute(
            ToolInput.Text(encrypted.output.primaryText, options = mapOf("mode" to "decrypt", "passphrase" to "wrong")),
            ctx,
        )
        assertThat(badPass).isInstanceOf(ToolResult.Failure::class.java)
    }
}
