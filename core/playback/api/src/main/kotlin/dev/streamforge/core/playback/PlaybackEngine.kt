package dev.streamforge.core.playback

import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow

/**
 * The only playback surface feature modules see. The implementation (core:playback:media3)
 * owns an ExoPlayer inside a MediaSessionService and talks to it through a MediaController;
 * none of that leaks here (ADR-02). All methods must be called on the main thread (D2).
 */
interface PlaybackEngine {
    val snapshot: StateFlow<PlaybackSnapshot>

    /** Player to attach to a video surface. Null until the controller is connected. */
    val surfacePlayer: StateFlow<Player?>

    /** Binds to the playback service. Safe to call repeatedly. */
    suspend fun connect()

    /** Releases the controller binding; the service stops itself when idle. */
    fun disconnect()

    fun load(contentId: String, startPositionMs: Long? = null, playWhenReady: Boolean = true)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setSpeed(speed: Float)

    /** Null selects adaptive (ABR) quality. */
    fun selectVideoQuality(option: VideoQualityOption?)
    fun selectAudioTrack(option: TrackOption)

    /** Null disables subtitles. */
    fun selectSubtitleTrack(option: TrackOption?)
    fun retry()
    fun skipToNext()

    /** PiP caps video resolution to the window to save bandwidth (spec §6–7). */
    fun onPictureInPictureChanged(inPip: Boolean, windowHeightPx: Int)

    /** Lifecycle STOPPED without PiP: pause and persist position (product decision 3.2a). */
    fun onBackgrounded()
}

/** Preloading is in-process only (D1): the hero and next episode are warmed before play. */
interface PreloadCoordinator {
    fun setPreloadCandidates(contentIds: List<String>)
    fun clear()
}

/** Device media capabilities for Stats for nerds and the dev-tools DRM panel. */
data class DrmCapabilities(
    val widevineSupported: Boolean,
    val widevineSecurityLevel: String?,
    val hdcpLevel: String?,
    val maxHdcpLevel: String?,
    val widevineVersion: String?,
    val clearKeySupported: Boolean,
    val error: String? = null,
)

interface DeviceMediaInfo {
    fun drmCapabilities(): DrmCapabilities
    val isEmulator: Boolean
}
