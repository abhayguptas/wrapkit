package dev.wrapkit.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmark suite measuring cold launch latency and frame timings across the release-minified
 * WrapKit application (:app benchmark buildType).
 */
@RunWith(AndroidJUnit4::class)
class WrapKitStartupBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun startupColdBaseline() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            iterations = 3,
            startupMode = StartupMode.COLD,
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.text("WRAPKIT")), LAUNCH_TIMEOUT_MS)
        }
    }

    @Test
    fun browseToolsFrameTiming() {
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            iterations = 3,
            startupMode = StartupMode.WARM,
            setupBlock = {
                pressHome()
                startActivityAndWait()
                device.wait(Until.hasObject(By.text("Tools")), LAUNCH_TIMEOUT_MS)
                device.findObject(By.text("Tools"))?.click()
                device.wait(Until.hasObject(By.text("Filter all tools…")), LAUNCH_TIMEOUT_MS)
            },
        ) {
            val scroller = device.findObject(By.scrollable(true))
            scroller?.setGestureMargin(device.displayWidth / 5)
            scroller?.fling(Direction.DOWN)
            device.waitForIdle()
            scroller?.fling(Direction.UP)
            device.waitForIdle()
        }
    }

    private companion object {
        const val PACKAGE_NAME = "dev.wrapkit.android"
        const val LAUNCH_TIMEOUT_MS = 5_000L
    }
}
