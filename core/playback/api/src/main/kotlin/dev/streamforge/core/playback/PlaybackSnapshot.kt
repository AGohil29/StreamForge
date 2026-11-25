package dev.streamforge.core.playback

import dev.streamforge.core.model.PlaybackMarkers

data class VideoQualityOption(val height: Int, val bitrate: Int, val groupIndex: Int, val trackIndex: Int) {
    val label: String get() = "${height}p"
}

data class TrackOption(val id: String, val label: String, val language: String?, val groupIndex: Int, val trackIndex: Int)

data class StatsForNerds(
    val videoFormat: String? = null,
    val resolution: String? = null,
    val videoBitrate: Int? = null,
    val bandwidthEstimate: Long? = null,
    val bufferedAheadMs: Long = 0,
    val droppedFrames: Int = 0,
    val decoderName: String? = null,
    val drm: String? = null,
    val streamLabel: String? = null,
    val ttffMs: Long? = null,
    val networkType: String? = null,
)

data class PlaybackErrorInfo(
    val category: PlaybackErrorCategory,
    val code: Int,
    val message: String,
    val retryable: Boolean,
)

data class PlaybackSnapshot(
    val phase: PlaybackPhase = PlaybackPhase.Idle,
    val contentId: String? = null,
    val title: String = "",
    val subtitle: String? = null,
    val positionMs: Long = 0,
    val bufferedPositionMs: Long = 0,
    val durationMs: Long = 0,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val speed: Float = 1f,
    val videoQualities: List<VideoQualityOption> = emptyList(),
    val selectedQuality: VideoQualityOption? = null,
    val audioTracks: List<TrackOption> = emptyList(),
    val selectedAudio: TrackOption? = null,
    val subtitleTracks: List<TrackOption> = emptyList(),
    val selectedSubtitle: TrackOption? = null,
    val markers: PlaybackMarkers = PlaybackMarkers(),
    val nextContentId: String? = null,
    val isDrmProtected: Boolean = false,
    val stats: StatsForNerds = StatsForNerds(),
) {
    val error: PlaybackErrorInfo? get() = (phase as? PlaybackPhase.Failed)?.error
    val isBuffering: Boolean get() = phase is PlaybackPhase.Buffering || phase is PlaybackPhase.Preparing
    val showSkipIntro: Boolean
        get() {
            val start = markers.introStartMs ?: return false
            val end = markers.introEndMs ?: return false
            return positionMs in start..end
        }
    val inCredits: Boolean get() = markers.creditsStartMs?.let { positionMs >= it } ?: false
}
