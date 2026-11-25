package dev.streamforge.core.model

enum class StreamFormat { HLS, DASH, PROGRESSIVE }

enum class DrmScheme { NONE, WIDEVINE, CLEARKEY }

data class DrmSpec(
    val scheme: DrmScheme,
    val licenseUrl: String? = null,
    val licenseHeaders: Map<String, String> = emptyMap(),
    /** ClearKey only: key id (hex) to key (hex). Delivered by the entitlement API, never hardcoded. */
    val clearKeys: Map<String, String> = emptyMap(),
    val multiSession: Boolean = false,
) {
    companion object {
        val None = DrmSpec(DrmScheme.NONE)
    }
}

data class SideloadedSubtitle(val url: String, val language: String, val label: String, val mimeType: String)

data class OfflineEntitlement(
    val allowed: Boolean,
    val storageDays: Int = 30,
    val playbackWindowHours: Int = 48,
)

/**
 * Everything the playback engine needs to start a session. Produced by the playback API
 * (server-driven) and resolved per profile. The engine never trusts URLs from UI callers —
 * it resolves a [PlaybackSpec] from a content id (see D1 in ENGINEERING_DECISIONS).
 */
data class PlaybackSpec(
    val contentId: String,
    val titleId: String,
    val title: String,
    val subtitle: String?,
    val artworkUrl: String,
    val streamUrl: String,
    val format: StreamFormat,
    val drm: DrmSpec,
    val sideloadedSubtitles: List<SideloadedSubtitle>,
    val markers: PlaybackMarkers,
    val nextContentId: String?,
    val offline: OfflineEntitlement,
    /** Human-readable note shown in Stats for nerds, e.g. "Demo stream: Apple bipbop (HLS fMP4)". */
    val streamLabel: String,
    val isDemoStream: Boolean,
)

data class PlaybackProgress(
    val contentId: String,
    val titleId: String,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAtEpochMs: Long,
)
