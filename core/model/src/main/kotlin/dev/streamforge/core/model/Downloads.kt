package dev.streamforge.core.model

enum class DownloadState { QUEUED, DOWNLOADING, PAUSED, WAITING_FOR_REQUIREMENTS, COMPLETED, FAILED, REMOVING, EXPIRED }

enum class DownloadQuality(val maxVideoHeight: Int, val label: String) {
    STANDARD(540, "Standard"),
    HIGH(1080, "High"),
}

data class DownloadItem(
    val contentId: String,
    val titleId: String,
    val title: String,
    val subtitle: String?,
    val artworkUrl: String,
    val state: DownloadState,
    val percent: Float,
    val bytesDownloaded: Long,
    val quality: DownloadQuality,
    val expiresAtEpochMs: Long?,
    val failureReason: String?,
)

data class StorageInfo(val usedByDownloadsBytes: Long, val availableBytes: Long)
