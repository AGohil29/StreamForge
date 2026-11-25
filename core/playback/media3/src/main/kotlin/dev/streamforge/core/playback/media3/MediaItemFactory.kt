package dev.streamforge.core.playback.media3

import android.os.Bundle
import android.util.Base64
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import dev.streamforge.core.model.DrmScheme
import dev.streamforge.core.model.PlaybackSpec
import dev.streamforge.core.model.StreamFormat

/**
 * Deterministic PlaybackSpec → MediaItem mapping. Determinism matters: the preload manager finds a
 * preloaded source by MediaItem equality, so the same spec must always produce an equal item.
 */
class MediaItemFactory(private val clearKeys: ClearKeyRegistry) {

    fun create(spec: PlaybackSpec, offlineKeySetId: ByteArray? = null): MediaItem {
        val builder = MediaItem.Builder()
            .setMediaId(spec.contentId)
            .setUri(spec.streamUrl.toUri())
            .setMimeType(
                when (spec.format) {
                    StreamFormat.HLS -> MimeTypes.APPLICATION_M3U8
                    StreamFormat.DASH -> MimeTypes.APPLICATION_MPD
                    StreamFormat.PROGRESSIVE -> null
                },
            )
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(spec.title)
                    .setSubtitle(spec.subtitle)
                    .setArtworkUri(spec.artworkUrl.toUri())
                    .setExtras(Bundle().apply { putString(EXTRA_TITLE_ID, spec.titleId) })
                    .build(),
            )
            .setSubtitleConfigurations(
                spec.sideloadedSubtitles.map {
                    MediaItem.SubtitleConfiguration.Builder(it.url.toUri())
                        .setMimeType(it.mimeType)
                        .setLanguage(it.language)
                        .setLabel(it.label)
                        .build()
                },
            )
        when (spec.drm.scheme) {
            DrmScheme.NONE -> Unit

            DrmScheme.WIDEVINE -> builder.setDrmConfiguration(
                MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                    .setLicenseUri(spec.drm.licenseUrl)
                    .setLicenseRequestHeaders(spec.drm.licenseHeaders)
                    .setMultiSession(spec.drm.multiSession)
                    .setKeySetId(offlineKeySetId)
                    .build(),
            )

            DrmScheme.CLEARKEY -> {
                clearKeys.register(spec.contentId, clearKeyJson(spec.drm.clearKeys))
                builder.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).build())
            }
        }
        return builder.build()
    }

    companion object {
        const val EXTRA_TITLE_ID = "sf.titleId"

        /** W3C EME ClearKey JSON Web Key set: hex key ids/keys → base64url without padding. */
        fun clearKeyJson(keys: Map<String, String>): ByteArray {
            fun b64(hex: String): String {
                val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            }
            val entries = keys.entries.joinToString(",") { (kid, k) -> """{"kty":"oct","kid":"${b64(kid)}","k":"${b64(k)}"}""" }
            return """{"keys":[$entries],"type":"temporary"}""".encodeToByteArray()
        }
    }
}
