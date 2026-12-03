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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WrapKitAccessibilityAndLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun accessibilityTouchTargetsAndTalkBackSemantics_meetMinimumBounds() {
        composeRule.onNodeWithText("WRAPKIT").assertIsDisplayed()

        // Top bar search action must maintain a >= 48dp touch target and TalkBack description.
        composeRule.onNodeWithContentDescription("Search tools")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithText("Tools").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Filter all tools…").assertIsDisplayed()
        composeRule.onNode(hasText("ALL TOOLS (", substring = true)).assertIsDisplayed()

        composeRule.onAllNodesWithContentDescription("Favorite")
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
        composeRule.onNodeWithText("AUDITED LIBRARIES (211)").assertIsDisplayed()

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
}
