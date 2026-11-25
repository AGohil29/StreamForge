package dev.streamforge.core.testing

import androidx.media3.common.Player
import dev.streamforge.core.playback.PlaybackEngine
import dev.streamforge.core.playback.PlaybackSnapshot
import dev.streamforge.core.playback.TrackOption
import dev.streamforge.core.playback.VideoQualityOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Records commands; tests drive [snapshotState] directly. Lets player UI/VM tests run without Media3. */
class FakePlaybackEngine : PlaybackEngine {
    val snapshotState = MutableStateFlow(PlaybackSnapshot())
    override val snapshot: StateFlow<PlaybackSnapshot> = snapshotState
    override val surfacePlayer: StateFlow<Player?> = MutableStateFlow(null)
    val commands = mutableListOf<String>()
    var connected = false

    override suspend fun connect() {
        connected = true
        commands += "connect"
    }
    override fun disconnect() {
        connected = false
        commands += "disconnect"
    }
    override fun load(contentId: String, startPositionMs: Long?, playWhenReady: Boolean) {
        commands += "load:$contentId@$startPositionMs"
    }
    override fun play() {
        commands += "play"
    }
    override fun pause() {
        commands += "pause"
    }
    override fun seekTo(positionMs: Long) {
        commands += "seekTo:$positionMs"
    }
    override fun seekBy(deltaMs: Long) {
        commands += "seekBy:$deltaMs"
    }
    override fun setSpeed(speed: Float) {
        commands += "speed:$speed"
    }
    override fun selectVideoQuality(option: VideoQualityOption?) {
        commands += "quality:${option?.height}"
    }
    override fun selectAudioTrack(option: TrackOption) {
        commands += "audio:${option.language}"
    }
    override fun selectSubtitleTrack(option: TrackOption?) {
        commands += "text:${option?.language}"
    }
    override fun retry() {
        commands += "retry"
    }
    override fun skipToNext() {
        commands += "next"
    }
    override fun onPictureInPictureChanged(inPip: Boolean, windowHeightPx: Int) {
        commands += "pip:$inPip"
    }
    override fun onBackgrounded() {
        commands += "background"
    }
}
