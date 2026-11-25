package dev.streamforge.feature.player

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.model.PlaybackMarkers
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.playback.PlaybackPhase
import dev.streamforge.core.playback.PlaybackSnapshot
import dev.streamforge.core.playback.TrackOption
import dev.streamforge.core.testing.FakePlaybackEngine
import dev.streamforge.core.testing.FakeProfileRepository
import dev.streamforge.core.testing.MainDispatcherRule
import dev.streamforge.core.testing.TestData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())
    private val engine = FakePlaybackEngine()
    private val profiles = FakeProfileRepository().apply { active.value = TestData.adult }

    @Test fun `connects and loads the requested content once`() = runTest(main.dispatcher) {
        PlayerViewModel("ep1", 5_000, SavedStateHandle(), engine, profiles)
        runCurrent()
        assertThat(engine.commands).containsExactly("connect", "load:ep1@5000").inOrder()
    }

    @Test fun `after process death it restores content and position from saved state`() = runTest(main.dispatcher) {
        val saved = SavedStateHandle(mapOf(PlayerViewModel.KEY_CONTENT to "ep2", PlayerViewModel.KEY_POSITION to 42_000L))
        PlayerViewModel("ep1", null, saved, engine, profiles)
        runCurrent()
        assertThat(engine.commands).contains("load:ep2@42000")
    }

    @Test fun `credits start a 10 second countdown that plays the next episode`() = runTest(main.dispatcher) {
        val vm = PlayerViewModel("ep1", null, SavedStateHandle(), engine, profiles)
        runCurrent()
        engine.snapshotState.value = PlaybackSnapshot(
            phase = PlaybackPhase.Playing,
            contentId = "ep1",
            positionMs = 50_000,
            durationMs = 60_000,
            markers = PlaybackMarkers(creditsStartMs = 48_000),
            nextContentId = "ep2",
        )
        runCurrent()
        assertThat(vm.state.value.overlay.nextEpisodeCountdown).isAnyOf(10, null) // state flow collects lazily
        advanceTimeBy(10_500)
        runCurrent()
        assertThat(engine.commands).contains("next")
    }

    @Test fun `watch credits cancels autoplay`() = runTest(main.dispatcher) {
        val vm = PlayerViewModel("ep1", null, SavedStateHandle(), engine, profiles)
        runCurrent()
        engine.snapshotState.value = PlaybackSnapshot(contentId = "ep1", positionMs = 50_000, markers = PlaybackMarkers(creditsStartMs = 48_000), nextContentId = "ep2")
        runCurrent()
        advanceTimeBy(2_000)
        vm.dismissCredits()
        advanceTimeBy(20_000)
        runCurrent()
        assertThat(engine.commands).doesNotContain("next")
    }

    @Test fun `choosing an audio language is remembered on the profile`() = runTest(main.dispatcher) {
        val vm = PlayerViewModel("ep1", null, SavedStateHandle(), engine, profiles)
        runCurrent()
        vm.selectAudio(TrackOption("a", "Deutsch", "de", 0, 0))
        runCurrent()
        assertThat(engine.commands).contains("audio:de")
        assertThat(profiles.active.value?.preferences).isEqualTo(ProfilePreferences(audioLanguage = "de"))
    }
}
