package dev.streamforge.core.playback.media3

import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import dev.streamforge.core.playback.PlaybackErrorCategory
import dev.streamforge.core.playback.PlaybackErrorInfo

/** Maps Media3 error codes to recovery categories (spec §8 table). */
@UnstableApi
object PlaybackErrorMapper {
    fun map(e: PlaybackException): PlaybackErrorInfo {
        val category = when (e.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT,
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
            -> PlaybackErrorCategory.NETWORK

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> httpCategory(e)

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            -> PlaybackErrorCategory.PARSING

            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED,
            -> PlaybackErrorCategory.DRM_LICENSE_AUTH

            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED -> PlaybackErrorCategory.DRM_PROVISIONING

            PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
            PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
            -> PlaybackErrorCategory.DRM_SECURITY_LEVEL

            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED -> PlaybackErrorCategory.ENTITLEMENT

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> PlaybackErrorCategory.DECODER

            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            -> PlaybackErrorCategory.AUDIO_TRACK

            else -> PlaybackErrorCategory.UNKNOWN
        }
        return PlaybackErrorInfo(category, e.errorCode, userMessage(category), retryable = category != PlaybackErrorCategory.PARSING && category != PlaybackErrorCategory.ENTITLEMENT)
    }

    private fun httpCategory(e: PlaybackException): PlaybackErrorCategory {
        val code = (e.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode ?: return PlaybackErrorCategory.HTTP_SERVER
        return when (code) {
            401, 403, 410 -> PlaybackErrorCategory.HTTP_EXPIRED_URL
            in 500..599 -> PlaybackErrorCategory.HTTP_SERVER
            404 -> PlaybackErrorCategory.PARSING
            else -> PlaybackErrorCategory.HTTP_SERVER
        }
    }

    fun userMessage(c: PlaybackErrorCategory): String = when (c) {
        PlaybackErrorCategory.NETWORK -> "Connection lost. We'll resume when you're back online."
        PlaybackErrorCategory.HTTP_EXPIRED_URL -> "The stream link expired. Refreshing…"
        PlaybackErrorCategory.HTTP_SERVER -> "The video server is having trouble."
        PlaybackErrorCategory.DRM_LICENSE_AUTH -> "We couldn't get a playback licence for this title."
        PlaybackErrorCategory.DRM_PROVISIONING -> "This device couldn't be set up for protected playback."
        PlaybackErrorCategory.DRM_SECURITY_LEVEL -> "This device can't play this title at the requested quality."
        PlaybackErrorCategory.DECODER -> "This device couldn't decode the video."
        PlaybackErrorCategory.AUDIO_TRACK -> "Audio output failed."
        PlaybackErrorCategory.PARSING -> "This stream is unavailable."
        PlaybackErrorCategory.ENTITLEMENT -> "This title can't be played on this device."
        PlaybackErrorCategory.UNKNOWN -> "Something went wrong during playback."
    }
}
