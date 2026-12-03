package dev.wrapkit.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentGroup
import com.tom_roush.pdfbox.pdmodel.graphics.optionalcontent.PDOptionalContentProperties
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import dev.wrapkit.core.model.EphemeralJobWorkspace
import dev.wrapkit.core.model.InputStreamSource
import dev.wrapkit.core.model.ProgressReporter
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.WrapKitFileType
import dev.wrapkit.engines.platform.PdfRedactorEngine
import dev.wrapkit.engines.platform.PdfSanitizationAuditor
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.coroutines.EmptyCoroutineContext

class WrapKitEndToEndUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeTabsSearchSettingsLicensesAndToolExecutionWorkEndToEnd() {
        composeRule.activityRule.scenario.onActivity { activity ->
            val vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
            vm.setAppLanguageTag("en")
            vm.completeOnboarding()
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("wrapkit_onboard_skip").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()

        // 1. Verify Home Dashboard and custom Network Isolation overlay dialog
        composeRule.onNodeWithText("EVERYTHING YOU NEED.").assertIsDisplayed()
        composeRule.onNodeWithText("ON YOUR DEVICE.").assertIsDisplayed()
        composeRule.onNodeWithText("LOCAL · 0 UPLOADS").performClick()
        composeRule.onNodeWithText("PRIVACY ARCHITECTURE").assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()

        // 2. Navigate through Tools (all 139 tools across 12 categories), Recent, and Settings tabs
        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("ALL TOOLS (139)").assertIsDisplayed()

        composeRule.onNodeWithText("Recent").performClick()
        composeRule.onNodeWithText("RECENTLY USED TOOLS").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("SETTINGS & PRIVACY AUDIT").assertIsDisplayed()
        composeRule.onNodeWithText("ABOUT & OPEN SOURCE LICENSES").performScrollTo().performClick()
        composeRule.onNodeWithText("OPEN SOURCE & BUILD").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()

        // 3. Open Global Search and run JSON Formatter
        composeRule.onNodeWithContentDescription("Search tools").performClick()
        composeRule.onNodeWithText("Search tools, formats…")
            .performTextInput("JSON Formatter")
        composeRule.onAllNodesWithText("JSON FORMATTER").onFirst().performClick()

        composeRule.onNodeWithText("Type, paste, or choose a local file…")
            .performTextInput("""{"app":"wrapkit","safe":true}""")
        composeRule.onNodeWithText("Run JSON Formatter").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("\"app\": \"wrapkit\"", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("\"app\": \"wrapkit\"", substring = true).assertIsDisplayed()
    }

    @Test
    fun milestone4b_pdfRedactorPurgesTextMetadataAnnotationsAcroFormAndOcgLayersOnRealAndroid() {
        runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(ctx)

        val workDir = File(ctx.cacheDir, "redact_art_test").apply {
            deleteRecursively()
            mkdirs()
        }
        val inputPdf = File(workDir, "adversarial_input.pdf")

        PDDocument().use { doc ->
            val page = PDPage()
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                cs.newLineAtOffset(50f, 700f)
                cs.showText("SECRET_CLIENT_TOKEN_777 alice@secretcorp.test SSN 123-45-6789")
                cs.endText()
            }
            doc.documentInformation = PDDocumentInformation().apply {
                author = "Hidden Author Name"
                title = "Internal Secret Memo"
            }
            doc.documentCatalog.metadata = PDMetadata(
                doc,
                ByteArrayInputStream("<x:xmpmeta>SecretXmpMetadata</x:xmpmeta>".toByteArray(StandardCharsets.UTF_8)),
            )
            doc.documentCatalog.cosObject.setItem(COSName.ACRO_FORM, COSDictionary())
            doc.documentCatalog.ocProperties = PDOptionalContentProperties().apply {
                addGroup(PDOptionalContentGroup("HiddenLayerName"))
            }
            page.annotations.add(
                PDAnnotationText().apply {
                    contents = "Hidden Comment Annotation Secret"
                },
            )
            doc.save(inputPdf)
        }

        val srcBytes = inputPdf.readBytes()
        val inputSource = InputStreamSource(
            id = "redact-test-src",
            displayName = "adversarial_input.pdf",
            declaredMimeType = "application/pdf",
            detectedType = WrapKitFileType.PDF,
            byteSize = srcBytes.size.toLong(),
            openBytes = { srcBytes },
            copyToFile = { dest -> inputPdf.copyTo(dest, overwrite = true) },
        )

        val execCtx = object : ToolExecutionContext {
            override val coroutineContext = EmptyCoroutineContext
            override val workspace = object : EphemeralJobWorkspace {
                override val rootDir: File = workDir
                override fun allocateTempFile(prefix: String, suffix: String): File =
                    File.createTempFile(prefix, suffix, workDir)
            }
            override val progress = ProgressReporter { _, _ -> }
            override val policy = ResourcePolicy()
            override fun checkCancelled() {}
        }

        val res = PdfRedactorEngine(ctx).execute(
            ToolInput.SingleFile(
                file = inputSource,
                options = mapOf(
                    "terms" to "SECRET_CLIENT_TOKEN_777",
                    "redact_emails" to "true",
                    "redact_ids" to "true",
                    "fidelity" to "150",
                ),
            ),
            execCtx,
        )

        assertThat(res).isInstanceOf(ToolResult.Success::class.java)
        val redactedFile = (res as ToolResult.Success).output.artifacts.single().file

        // Adversarial check on generated PDF: 0 extracted text, 0 metadata/annotations/AcroForm/OCG, 0 raw byte leaks
        val audit = PdfSanitizationAuditor.verifySanitizedOutput(
            outputFile = redactedFile,
            forbiddenTerms = listOf(
                "SECRET_CLIENT_TOKEN_777",
                "alice@secretcorp.test",
                "123-45-6789",
                "Hidden Author Name",
                "SecretXmpMetadata",
                "Hidden Comment Annotation Secret",
                "HiddenLayerName",
            ),
            runTextStripper = true,
        )
        assertThat(audit.passed).isTrue()
        assertThat(audit.extractedCharCount).isEqualTo(0)
        assertThat(audit.annotationCount).isEqualTo(0)
        assertThat(audit.hasMetadataStream).isFalse()
        assertThat(audit.hasDocumentInfo).isFalse()
        assertThat(audit.hasAcroForm).isFalse()
        assertThat(audit.hasHiddenLayers).isFalse()
        assertThat(audit.leakedTerms).isEmpty()

        workDir.deleteRecursively()
        }
    }
}
