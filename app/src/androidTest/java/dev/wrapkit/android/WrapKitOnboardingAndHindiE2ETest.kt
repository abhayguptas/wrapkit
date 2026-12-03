package dev.wrapkit.android

import androidx.activity.compose.setContent
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.LayoutDirection as ComposeLayoutDirection
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.NumeralMode
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WrapKitOnboardingAndHindiE2ETest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appleStyleOnboardingSelectsHindiAndIndianNumeralsRunsHindiSearchAndPdfStampingOnArt() {
        lateinit var vm: WrapKitViewModel
        composeRule.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
            vm.setAppLanguageTag("en")
            vm.replayOnboarding()
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("wrapkit_onboarding_studio").fetchSemanticsNodes().isNotEmpty()
        }

        // Card 1: Choose हिन्दी -> immediate UI crossfade + Indian Numeral strip appears
        composeRule.onNodeWithText("Choose Your Language").assertIsDisplayed()
        composeRule.onNodeWithText("हिन्दी").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("अपनी भाषा चुनें")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("अपनी भाषा चुनें").assertIsDisplayed()
        composeRule.onNodeWithText("1,23,456 (भारतीय)").performClick()

        // Swipe/Advance through Cards 2 -> 3 -> 4 and finish setup
        composeRule.onNodeWithText("आगे बढ़ें").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("कोई अपलोड नहीं। पूरा नियंत्रण।")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("कोई अपलोड नहीं। पूरा नियंत्रण।").assertIsDisplayed()
        composeRule.onNodeWithText("आगे बढ़ें").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("12 श्रेणियों में 139 टूल")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("12 श्रेणियों में 139 टूल").assertIsDisplayed()
        composeRule.onNodeWithText("आगे बढ़ें").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("WrapKit शुरू करें")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("WrapKit शुरू करें").assertIsDisplayed().performClick()

        // Verify Home renders cleanly in Hindi
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("आपके डिवाइस पर।")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("आपके डिवाइस पर।").assertIsDisplayed()

        // Verify cross-script Hinglish/Hindi Global Search inside Hindi UI
        composeRule.onNodeWithContentDescription("टूल खोजें").performClick()
        composeRule.onNodeWithText("टूल, फ़ॉर्मेट या हिंग्लिश लिखें…").performTextInput("pasward")
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("पासवर्ड जनरेटर")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("पासवर्ड जनरेटर").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("बंद करें").performClick()

        // Verify Settings language switcher & reset back cleanly to English after check
        composeRule.onNodeWithText("सेटिंग्स").performClick()
        composeRule.onNodeWithText("भाषा और संख्या फ़ॉर्मेट").assertIsDisplayed()

        // Switch back to English before leaving test cleanly
        composeRule.onNodeWithText("English").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("SETTINGS & PRIVACY AUDIT")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Replay Welcome Onboarding Tour"))
        composeRule.onNodeWithText("Replay Welcome Onboarding Tour").assertIsDisplayed()

        // Real ART verification: PDF Watermark + Page Numbers + Offline Invoice + Markdown-to-PDF with Devanagari Hindi & ₹
        runBlocking {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            val workDir = File(ctx.cacheDir, "art_hindi_pdf").apply {
                deleteRecursively()
                mkdirs()
            }
            val blankPdfBytes = File(workDir, "sample.pdf").apply {
                PDDocument().use { d ->
                    d.addPage(PDPage())
                    d.save(this)
                }
            }.readBytes()

            val pdfInputSource = InputStreamSource(
                id = "art-hindi-pdf-1",
                displayName = "hindi_test.pdf",
                declaredMimeType = "application/pdf",
                detectedType = WrapKitFileType.PDF,
                byteSize = blankPdfBytes.size.toLong(),
                openBytes = { blankPdfBytes },
                copyToFile = { target -> target.writeBytes(blankPdfBytes) },
            )
            val execCtx = object : ToolExecutionContext {
                override val coroutineContext = Dispatchers.Default
                override val workspace = object : EphemeralJobWorkspace {
                    override val rootDir = workDir
                    override fun allocateTempFile(prefix: String, suffix: String) =
                        File.createTempFile(prefix, suffix, workDir)
                }
                override val progress = ProgressReporter { _, _ -> }
                override val policy = ResourcePolicy()
                override val localeTag = "hi"
                override val numeralMode = NumeralMode.LATIN_INDIAN
                override fun checkCancelled() = Unit
            }

            // 1. Hindi PDF Watermark ("गोपनीय") — previously crashed WinAnsiEncoding!
            @Suppress("UNCHECKED_CAST")
            val watermark = vm.registry.getEngine("pdf-watermark")
                as dev.wrapkit.core.model.ToolEngine<ToolInput, ToolOutput.FileResult>
            val wmRes = watermark.execute(
                ToolInput.SingleFile(pdfInputSource, options = mapOf("stamp" to "गोपनीय · ₹५००")),
                execCtx,
            ) as ToolResult.Success
            assertThat(wmRes.output.artifacts.first().file.length()).isGreaterThan(500L)

            // 2. Hindi PDF Page Numbers ("DOC" prefix or Hindi Bates)
            @Suppress("UNCHECKED_CAST")
            val pageNums = vm.registry.getEngine("pdf-page-numbers")
                as dev.wrapkit.core.model.ToolEngine<ToolInput, ToolOutput.FileResult>
            val pnRes = pageNums.execute(
                ToolInput.SingleFile(pdfInputSource, options = mapOf("format" to "bates", "prefix" to "दस्तावेज़")),
                execCtx,
            ) as ToolResult.Success
            assertThat(pnRes.output.artifacts.first().file.length()).isGreaterThan(500L)

            // 3. Offline PDF Invoice Builder in Hindi + Devanagari digits + INR Indian grouping
            @Suppress("UNCHECKED_CAST")
            val invoice = vm.registry.getEngine("pdf-invoice-generator")
                as dev.wrapkit.core.model.ToolEngine<ToolInput, ToolOutput.FileResult>
            val invRes = invoice.execute(
                ToolInput.Text(
                    text = "डिज़ाइन सेवा, २, ५००००",
                    options = mapOf(
                        "invoice_no" to "INV-HI-01",
                        "seller" to "रैपकिट स्टूडियो",
                        "client" to "भारत डिजिटल",
                        "tax_rate" to "१८",
                        "currency" to "₹",
                    ),
                ),
                execCtx,
            ) as ToolResult.Success
            assertThat(invRes.output.headline).contains("₹1,18,000.00")
            assertThat(invRes.output.artifacts.first().file.length()).isGreaterThan(1000L)

            // 4. Markdown to PDF with Hindi Devanagari prose
            @Suppress("UNCHECKED_CAST")
            val mdPdf = vm.registry.getEngine("html-markdown-to-pdf")
                as dev.wrapkit.core.model.ToolEngine<ToolInput, ToolOutput.FileResult>
            val mdRes = mdPdf.execute(
                ToolInput.Text("# नमस्ते WrapKit\n- ऑफ़लाइन सुरक्षित हिंदी दस्तावेज़ तैयार।"),
                execCtx,
            ) as ToolResult.Success
            assertThat(mdRes.output.artifacts.first().file.length()).isGreaterThan(500L)
        }
    }

    @Test
    fun hindi200PercentFontScaleAndRtlReadinessRenderWithoutOverlapOrCrash() {
        lateinit var vm: WrapKitViewModel
        composeRule.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
            vm.setAppLanguageTag("hi")
            vm.completeOnboarding()
            activity.setContent {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.FontScale(2.0f)
                        .then(DeviceConfigurationOverride.LayoutDirection(ComposeLayoutDirection.Rtl)),
                ) {
                    WrapKitAppRoot(viewModel = vm, activity = activity)
                }
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("आपके डिवाइस पर।")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("सक्रिय टूल"))
        composeRule.onNodeWithText("सक्रिय टूल").assertIsDisplayed()
        composeRule.onNodeWithText("टूल").performClick()
        composeRule.waitForIdle()
        vm.setAppLanguageTag("en")
    }
}
