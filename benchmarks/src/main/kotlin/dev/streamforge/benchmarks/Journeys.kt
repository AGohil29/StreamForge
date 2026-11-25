package dev.streamforge.benchmarks

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

const val PACKAGE = "dev.streamforge"

/** Gets from a cold launch to Home regardless of whether the app is signed in. */
fun MacrobenchmarkScope.reachHome() {
    waitForAny(listOf(By.res("login_demo"), By.text("Who's watching?"), By.res("hero_play")))
    device.findObject(By.res("login_demo"))?.click()
    waitForAny(listOf(By.text("Who's watching?"), By.res("hero_play")))
    device.findObject(By.res("profile_Demo"))?.click()
    device.wait(Until.hasObject(By.res("home_list")), 20_000)
}

fun MacrobenchmarkScope.scrollHome() {
    val list = device.findObject(By.res("home_list")) ?: return
    list.setGestureMargin(device.displayWidth / 5)
    repeat(3) { list.fling(Direction.DOWN) }
    repeat(3) { list.fling(Direction.UP) }
    device.findObject(By.res("rail_trending"))?.let { rail ->
        rail.setGestureMargin(device.displayWidth / 5)
        rail.fling(Direction.RIGHT)
    }
}

private fun MacrobenchmarkScope.waitForAny(selectors: List<androidx.test.uiautomator.BySelector>, timeoutMs: Long = 20_000) {
    val end = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < end) {
        if (selectors.any { device.hasObject(it) }) return
        Thread.sleep(200)
    }
}
