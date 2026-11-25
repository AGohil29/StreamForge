package dev.streamforge.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real app, real mock backend, real third-party test stream. Requires network; run on an emulator
 * or device: ./gradlew :app:connectedMockDebugAndroidTest
 */
@OptIn(ExperimentalTestApi::class)
@LargeTest
@RunWith(AndroidJUnit4::class)
class EndToEndPlaybackTest {

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun signInPickProfileAndPlaySintel() {
        // Start state depends on earlier runs: login, profile picker, or home.
        compose.waitUntilAtLeastOneExists(hasTestTag("login_demo") or hasText("Who's watching?") or hasTestTag("hero_play"), 20_000)
        if (compose.onAllNodesWithTag("login_demo").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("login_demo").performScrollTo().performClick()
        }
        if (compose.onAllNodesWithTag("hero_play").fetchSemanticsNodes().isEmpty()) {
            compose.waitUntilAtLeastOneExists(hasTestTag("profile_Demo"), 20_000)
            compose.onNodeWithTag("profile_Demo").performClick()
        }
        compose.waitUntilAtLeastOneExists(hasTestTag("hero_play"), 20_000)
        compose.onAllNodesWithTag("hero_play").onFirst().performClick()

        // Playing for real: the seek bar's description moves past 0:03 within 30 s.
        compose.waitUntilAtLeastOneExists(hasTestTag("player_root"), 10_000)
        compose.waitUntil(30_000) {
            compose.onAllNodesWithTag("seek_bar").fetchSemanticsNodes().any { node ->
                node.config.toString().let { Regex("Seek, (\\d+):(\\d+)").find(it)?.let { m -> m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() >= 3 } ?: false }
            } || run {
                // Controls auto-hide; tap to reveal them so the seek bar is in the tree.
                compose.onNodeWithTag("player_root").performClick()
                false
            }
        }
        compose.waitUntilAtLeastOneExists(hasContentDescription("Pause"), 5_000)
    }
}
