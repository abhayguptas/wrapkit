package dev.wrapkit.android

import android.content.pm.ServiceInfo
import android.os.Build
import androidx.activity.compose.setContent
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WrapKitAccessibilityAndLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun dismissOnboardingIfPresent() {
        composeRule.activityRule.scenario.onActivity { activity ->
            val vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
            vm.setAppLanguageTag("en")
            vm.completeOnboarding()
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("wrapkit_onboard_skip").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun accessibilityTouchTargetsAndTalkBackSemantics_meetMinimumBounds() {
        dismissOnboardingIfPresent()
        composeRule.onNodeWithText("WRAPKIT").assertIsDisplayed()

        // Top bar search action must maintain a >= 48dp touch target and TalkBack description.
        composeRule.onNodeWithContentDescription("Search tools")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithText("Tools").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Filter all tools…").assertIsDisplayed()
        composeRule.onNode(hasText("ALL TOOLS (", substring = true)).assertIsDisplayed()

        composeRule.onAllNodesWithContentDescription("Add favorite")
            .onFirst()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("ABOUT & OPEN SOURCE LICENSES")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithText("WrapKit v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            .assertIsDisplayed()
        composeRule.onNodeWithText("APK SIGNING SHA-256").assertIsDisplayed()
        composeRule.onNodeWithText("AUDITED LIBRARIES (212)").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Copy SHA-256 fingerprint")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithContentDescription("Close")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
    }

    @Test
    fun expandedTabletLayout_rendersSideNavigationRail() {
        dismissOnboardingIfPresent()
        composeRule.activityRule.scenario.onActivity { activity ->
            val vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
            activity.setContent {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.ForcedSize(DpSize(960.dp, 720.dp)),
                ) {
                    WrapKitAppRoot(viewModel = vm, activity = activity)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wrapkit_nav_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("wrapkit_bottom_bar").assertDoesNotExist()

        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("Filter all tools…").assertIsDisplayed()
    }

    @Test
    fun fontScale200Percent_rendersHomeToolsAndLicensesWithoutOverflowCrash() {
        dismissOnboardingIfPresent()
        composeRule.activityRule.scenario.onActivity { activity ->
            val vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
            activity.setContent {
                DeviceConfigurationOverride(
                    DeviceConfigurationOverride.FontScale(2.0f),
                ) {
                    WrapKitAppRoot(viewModel = vm, activity = activity)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("WRAPKIT").assertIsDisplayed()
        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("Filter all tools…").performTextInput("sha")
        composeRule.onNodeWithTag("tools_lazy_column")
            .performScrollToNode(hasText("Hash & Checksum Generator", ignoreCase = true))
        composeRule.onNode(hasText("Hash & Checksum Generator", ignoreCase = true)).assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("ABOUT & OPEN SOURCE LICENSES")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("APK SIGNING SHA-256").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close").performClick()
    }

    @Test
    fun workManagerForegroundService_usesMediaProcessingOnAndroid15Plus() {
        val fgsType = MediaExportForegroundWorker.foregroundServiceTypeForCurrentApi()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            assertThat(fgsType).isEqualTo(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            assertThat(fgsType).isEqualTo(ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        }
    }

    @Test
    fun wave1CatalogIntegritySubGroupsAndSignaturePadAndSvgToPngWorkOnRealAndroid() {
        dismissOnboardingIfPresent()
        lateinit var vm: WrapKitViewModel
        composeRule.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[WrapKitViewModel::class.java]
        }
        val defs = vm.registry.definitions
        assertThat(defs).hasSize(139)
        val allIds = defs.map { it.id }.toSet()
        assertThat(allIds).hasSize(139)
        ToolCategory.entries.forEach { cat ->
            assertThat(vm.registry.countForCategory(cat)).isAtLeast(1)
        }
        defs.forEach { def ->
            def.relatedToolIds.forEach { rel ->
                assertThat(allIds).contains(rel)
            }
        }

        // Verify Home active tool count and Popular Workflows card
        composeRule.onNodeWithText("139").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Draw & Sign PDF"))
        composeRule.onNodeWithText("Draw & Sign PDF").performClick()
        composeRule.onNodeWithText("DRAW SIGNATURE PAD").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()

        // Verify Developer category FOCUS sub-group chips appear cleanly
        val devCount = vm.registry.countForCategory(ToolCategory.DEVELOPER)
        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("Developer ($devCount)").performScrollTo().performClick()
        composeRule.onNodeWithText("FOCUS").assertIsDisplayed()
        composeRule.onNodeWithText("Networking").performScrollTo().performClick()
        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasText("CIDR & IP Subnet Calc", ignoreCase = true))
        composeRule.onNode(hasText("CIDR & IP Subnet Calc", ignoreCase = true)).assertIsDisplayed()

        // Verify AndroidSVG real rasterizer + MarkdownToPdf on ART
        runBlocking {
            val ctx = object : dev.wrapkit.core.model.ToolExecutionContext {
                override val coroutineContext = kotlinx.coroutines.Dispatchers.Default
                override val workspace = object : dev.wrapkit.core.model.EphemeralJobWorkspace {
                    override val rootDir = java.io.File(composeRule.activity.cacheDir, "art_w1").apply { mkdirs() }
                    override fun allocateTempFile(prefix: String, suffix: String) =
                        java.io.File.createTempFile(prefix, suffix, rootDir)
                }
                override val progress = dev.wrapkit.core.model.ProgressReporter { _, _ -> }
                override val policy = dev.wrapkit.core.model.ResourcePolicy()
                override fun checkCancelled() = Unit
            }
            @Suppress("UNCHECKED_CAST")
            val svgEngine = vm.registry.getEngine("svg-to-png")
                as dev.wrapkit.core.model.ToolEngine<ToolInput, ToolOutput.ImagePreviewResult>
            val svgOut = svgEngine.execute(
                ToolInput.Text("""<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64"><rect width="64" height="64" fill="#4D6FFF"/></svg>"""),
                ctx,
            ) as ToolResult.Success
            assertThat(svgOut.output.widthPx).isGreaterThan(0)
            assertThat(svgOut.output.artifact.file.length()).isGreaterThan(100L)

            @Suppress("UNCHECKED_CAST")
            val mdPdf = vm.registry.getEngine("html-markdown-to-pdf")
                as dev.wrapkit.core.model.ToolEngine<ToolInput, ToolOutput.FileResult>
            val pdfOut = mdPdf.execute(ToolInput.Text("# Wave 1 Report\n- Tested on ART"), ctx) as ToolResult.Success
            assertThat(pdfOut.output.artifacts.first().file.length()).isGreaterThan(500L)
        }
    }
}
