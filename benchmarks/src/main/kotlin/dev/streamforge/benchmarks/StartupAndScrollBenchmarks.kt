package dev.streamforge.benchmarks

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup with vs without the Baseline Profile, and home scrolling jank.
 * Run on the physical device for numbers you can quote: ./gradlew :benchmarks:connectedMockBenchmarkAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class StartupAndScrollBenchmarks {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test fun coldStartupNoCompilation() = startup(CompilationMode.None())

    @Test fun coldStartupBaselineProfile() = startup(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun startup(mode: CompilationMode) = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = 10,
        startupMode = StartupMode.COLD,
        compilationMode = mode,
    ) {
        pressHome()
        startActivityAndWait()
    }

    @Test fun homeScroll() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = 5,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        setupBlock = {
            pressHome()
            startActivityAndWait()
            reachHome()
        },
    ) {
        scrollHome()
    }
}
