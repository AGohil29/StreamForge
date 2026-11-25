package dev.streamforge.core.analytics

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Playback QoE events. Every timestamp is monotonic (`elapsedRealtime`, ms) so wall-clock changes
 * cannot corrupt durations. Events are produced by the Media3 AnalyticsListener adapter in
 * core:playback:media3 and folded into a [QoeSummary] by [QoeCalculator].
 */
@Serializable
sealed interface QoeEvent {
    val atMs: Long

    @Serializable
    @SerialName("play_requested")
    data class PlayRequested(override val atMs: Long, val contentId: String) : QoeEvent

    /** Breaks TTFF into phases (manifest, drm_license, first_segment...). */
    @Serializable
    @SerialName("startup_phase")
    data class StartupPhase(override val atMs: Long, val phase: String, val durationMs: Long) : QoeEvent

    @Serializable
    @SerialName("first_frame")
    data class FirstFrameRendered(override val atMs: Long) : QoeEvent

    @Serializable
    @SerialName("buffering_started")
    data class BufferingStarted(override val atMs: Long, val cause: BufferingCause) : QoeEvent

    @Serializable
    @SerialName("buffering_ended")
    data class BufferingEnded(override val atMs: Long) : QoeEvent

    @Serializable
    @SerialName("playing_changed")
    data class PlayingChanged(override val atMs: Long, val isPlaying: Boolean, val speed: Float = 1f) : QoeEvent

    @Serializable
    @SerialName("seek")
    data class Seek(override val atMs: Long, val fromMs: Long, val toMs: Long) : QoeEvent

    @Serializable
    @SerialName("video_format")
    data class VideoFormatChanged(override val atMs: Long, val bitrate: Int, val width: Int, val height: Int) : QoeEvent

    @Serializable
    @SerialName("bandwidth")
    data class BandwidthEstimate(override val atMs: Long, val bitsPerSecond: Long) : QoeEvent

    @Serializable
    @SerialName("frames")
    data class FrameCounters(override val atMs: Long, val rendered: Int, val dropped: Int) : QoeEvent

    @Serializable
    @SerialName("error")
    data class Error(override val atMs: Long, val category: String, val code: Int, val fatal: Boolean, val message: String?) : QoeEvent

    @Serializable
    @SerialName("recovery")
    data class RecoveryAttempt(override val atMs: Long, val cause: String, val attempt: Int) : QoeEvent

    @Serializable
    @SerialName("network")
    data class NetworkChanged(override val atMs: Long, val transport: String) : QoeEvent

    @Serializable
    @SerialName("completed")
    data class Completed(override val atMs: Long) : QoeEvent

    @Serializable
    @SerialName("ended")
    data class SessionEnded(override val atMs: Long, val reason: EndReason) : QoeEvent
}

@Serializable
enum class BufferingCause { INITIAL, SEEK, REBUFFER }

@Serializable
enum class EndReason { USER_EXIT, COMPLETED, ERROR, REPLACED, BACKGROUNDED }

/** Provenance — every session says where and how it was measured (NFR-HONEST-1). */
@Serializable
data class QoeSessionContext(
    val sessionId: String,
    val contentId: String,
    val streamLabel: String,
    val deviceModel: String,
    val osApi: Int,
    val isEmulator: Boolean,
    val buildType: String,
    val networkAtStart: String,
    val faultInjectionActive: Boolean,
    val drmScheme: String,
    val startedAtEpochMs: Long,
)
