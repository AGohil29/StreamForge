package dev.streamforge.core.playback

/** Errors grouped by what recovery makes sense — mapped from Media3 PlaybackException codes. */
enum class PlaybackErrorCategory {
    NETWORK,
    HTTP_EXPIRED_URL,
    HTTP_SERVER,
    DRM_LICENSE_AUTH,
    DRM_PROVISIONING,
    DRM_SECURITY_LEVEL,
    DECODER,
    AUDIO_TRACK,
    PARSING,
    ENTITLEMENT,
    UNKNOWN,
}

sealed interface RecoveryDecision {
    data class Retry(
        val category: PlaybackErrorCategory,
        val delayMs: Long,
        val requiresNetwork: Boolean = false,
        val refreshPlaybackUrl: Boolean = false,
        val capResolution: Boolean = false,
        val forceDecoderFallback: Boolean = false,
    ) : RecoveryDecision

    data object Fail : RecoveryDecision
}

/**
 * Recovery table from spec §8. Chunk-level retries already happen inside ExoPlayer's
 * LoadErrorHandlingPolicy; this policy handles what is left once ExoPlayer surfaces a fatal error.
 */
class RecoveryPolicy(
    private val sessionBudget: Int = 5,
    private val baseBackoffMs: Long = 1_000,
    private val maxBackoffMs: Long = 8_000,
) {
    fun decide(category: PlaybackErrorCategory, attempt: Int, isOnline: Boolean): RecoveryDecision {
        if (attempt > sessionBudget) return RecoveryDecision.Fail
        val backoff = (baseBackoffMs shl (attempt - 1).coerceAtMost(10)).coerceAtMost(maxBackoffMs)
        return when (category) {
            PlaybackErrorCategory.NETWORK ->
                RecoveryDecision.Retry(category, if (isOnline) backoff else 0, requiresNetwork = true)

            PlaybackErrorCategory.HTTP_EXPIRED_URL ->
                if (attempt <= 1) RecoveryDecision.Retry(category, 0, requiresNetwork = true, refreshPlaybackUrl = true) else RecoveryDecision.Fail

            PlaybackErrorCategory.HTTP_SERVER ->
                if (attempt <= 3) RecoveryDecision.Retry(category, backoff, requiresNetwork = true) else RecoveryDecision.Fail

            PlaybackErrorCategory.DRM_LICENSE_AUTH, PlaybackErrorCategory.DRM_PROVISIONING ->
                if (attempt <= 1) RecoveryDecision.Retry(category, 0, requiresNetwork = true, refreshPlaybackUrl = true) else RecoveryDecision.Fail

            PlaybackErrorCategory.DRM_SECURITY_LEVEL ->
                if (attempt <= 1) RecoveryDecision.Retry(category, 0, capResolution = true) else RecoveryDecision.Fail

            PlaybackErrorCategory.DECODER ->
                if (attempt <= 1) RecoveryDecision.Retry(category, 0, capResolution = true, forceDecoderFallback = true) else RecoveryDecision.Fail

            PlaybackErrorCategory.AUDIO_TRACK, PlaybackErrorCategory.UNKNOWN ->
                if (attempt <= 1) RecoveryDecision.Retry(category, backoff) else RecoveryDecision.Fail

            PlaybackErrorCategory.PARSING, PlaybackErrorCategory.ENTITLEMENT -> RecoveryDecision.Fail
        }
    }
}
