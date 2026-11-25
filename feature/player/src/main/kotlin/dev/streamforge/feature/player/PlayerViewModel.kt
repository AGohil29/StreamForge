package dev.streamforge.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.playback.PlaybackEngine
import dev.streamforge.core.playback.PlaybackSnapshot
import dev.streamforge.core.playback.TrackOption
import dev.streamforge.core.playback.VideoQualityOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerOverlayState(
    val controlsVisible: Boolean = true,
    val showStats: Boolean = false,
    val nextEpisodeCountdown: Int? = null,
    val creditsDismissed: Boolean = false,
)

data class PlayerUiState(val playback: PlaybackSnapshot = PlaybackSnapshot(), val overlay: PlayerOverlayState = PlayerOverlayState())

/**
 * Thin UI state holder: all playback logic lives in the engine/coordinator. Survives configuration
 * changes (NavEntry-scoped ViewModel); after process death it restores content id + position from
 * SavedStateHandle and reloads (interview question #4).
 */
@HiltViewModel(assistedFactory = PlayerViewModel.Factory::class)
class PlayerViewModel @AssistedInject constructor(
    @Assisted("contentId") initialContentId: String,
    @Assisted("start") initialStartMs: Long?,
    private val saved: SavedStateHandle,
    private val engine: PlaybackEngine,
    private val profiles: ProfileRepository,
) : ViewModel() {
    @AssistedFactory interface Factory {
        fun create(@Assisted("contentId") contentId: String, @Assisted("start") startPositionMs: Long?): PlayerViewModel
    }

    private val overlay = MutableStateFlow(PlayerOverlayState())
    private var hideJob: Job? = null
    private var countdownJob: Job? = null

    val state: StateFlow<PlayerUiState> = combine(engine.snapshot, overlay, ::PlayerUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerUiState())

    val surfacePlayer = engine.surfacePlayer

    init {
        val contentId = saved.get<String>(KEY_CONTENT) ?: initialContentId
        val start = saved.get<Long>(KEY_POSITION) ?: initialStartMs
        saved[KEY_CONTENT] = contentId
        viewModelScope.launch {
            engine.connect()
            // Re-attach without reloading if the service is already playing this content (e.g. after recreation).
            val current = engine.snapshot.value
            val alive = current.phase !is dev.streamforge.core.playback.PlaybackPhase.Released &&
                current.phase !is dev.streamforge.core.playback.PlaybackPhase.Idle
            if (current.contentId != contentId || !alive) engine.load(contentId, start)
        }
        viewModelScope.launch {
            engine.snapshot.collect { s ->
                if (s.contentId != null && s.positionMs > 0) {
                    saved[KEY_POSITION] = s.positionMs
                    saved[KEY_CONTENT] = s.contentId
                }
                maybeStartCountdown(s)
            }
        }
        scheduleHide()
    }

    fun togglePlay() {
        if (state.value.playback.isPlaying) engine.pause() else engine.play()
        scheduleHide()
    }

    fun seekBy(deltaMs: Long) {
        engine.seekBy(deltaMs)
        scheduleHide()
    }
    fun seekTo(positionMs: Long) {
        engine.seekTo(positionMs)
        scheduleHide()
    }
    fun setSpeed(speed: Float) = engine.setSpeed(speed)
    fun retry() = engine.retry()
    fun skipIntro() {
        state.value.playback.markers.introEndMs?.let(engine::seekTo)
    }

    fun selectQuality(option: VideoQualityOption?) = engine.selectVideoQuality(option)

    fun selectAudio(option: TrackOption) {
        engine.selectAudioTrack(option)
        persistPreference { it.copy(audioLanguage = option.language) }
    }

    fun selectSubtitle(option: TrackOption?) {
        engine.selectSubtitleTrack(option)
        persistPreference { it.copy(subtitlesEnabled = option != null, subtitleLanguage = option?.language ?: it.subtitleLanguage) }
    }

    fun toggleControls() {
        overlay.update { it.copy(controlsVisible = !it.controlsVisible) }
        scheduleHide()
    }

    fun showControls() {
        overlay.update { it.copy(controlsVisible = true) }
        scheduleHide()
    }
    fun toggleStats() = overlay.update { it.copy(showStats = !it.showStats) }

    fun playNextNow() {
        countdownJob?.cancel()
        overlay.update { it.copy(nextEpisodeCountdown = null, creditsDismissed = false) }
        saved.remove<Long>(KEY_POSITION)
        engine.skipToNext()
    }

    fun dismissCredits() {
        countdownJob?.cancel()
        overlay.update { it.copy(nextEpisodeCountdown = null, creditsDismissed = true) }
    }

    fun onPictureInPicture(inPip: Boolean, heightPx: Int) = engine.onPictureInPictureChanged(inPip, heightPx)
    fun onBackgrounded() = engine.onBackgrounded()

    private fun maybeStartCountdown(s: PlaybackSnapshot) {
        val o = overlay.value
        if (!s.inCredits || s.nextContentId == null || o.creditsDismissed || o.nextEpisodeCountdown != null || countdownJob?.isActive == true) return
        countdownJob = viewModelScope.launch {
            val autoplay = profiles.activeProfile.first()?.preferences?.autoplayNext ?: true
            if (!autoplay) {
                overlay.update { it.copy(nextEpisodeCountdown = -1) } // show "Next episode" without countdown
                return@launch
            }
            for (sec in COUNTDOWN_SECONDS downTo 1) {
                overlay.update { it.copy(nextEpisodeCountdown = sec) }
                delay(1_000)
            }
            playNextNow()
        }
    }

    private fun persistPreference(transform: (dev.streamforge.core.model.ProfilePreferences) -> dev.streamforge.core.model.ProfilePreferences) {
        viewModelScope.launch {
            val p = profiles.activeProfile.filterNotNull().first()
            profiles.updatePreferences(p.id, transform(p.preferences))
        }
    }

    private fun scheduleHide() {
        hideJob?.cancel()
        hideJob = viewModelScope.launch {
            delay(HIDE_DELAY_MS)
            if (state.value.playback.isPlaying) overlay.update { it.copy(controlsVisible = false) }
        }
    }

    override fun onCleared() {
        engine.pause()
        engine.disconnect()
    }

    companion object {
        const val KEY_CONTENT = "player.contentId"
        const val KEY_POSITION = "player.positionMs"
        const val HIDE_DELAY_MS = 3_500L
        const val COUNTDOWN_SECONDS = 10
    }
}
