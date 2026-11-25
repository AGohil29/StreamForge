package dev.streamforge.core.playback.media3

import android.media.MediaDrm
import android.os.Build
import androidx.media3.common.C
import dev.streamforge.core.playback.DeviceMediaInfo
import dev.streamforge.core.playback.DrmCapabilities
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceMediaInfoImpl @Inject constructor() : DeviceMediaInfo {

    override val isEmulator: Boolean by lazy {
        Build.FINGERPRINT.startsWith("generic") || Build.FINGERPRINT.contains("emulator") ||
            Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") ||
            Build.PRODUCT.contains("sdk_gphone") || Build.MODEL.contains("Emulator") || Build.MODEL.contains("Android SDK built for")
    }

    @Volatile private var cached: DrmCapabilities? = null

    override fun drmCapabilities(): DrmCapabilities = cached ?: query().also { cached = it }

    private fun query(): DrmCapabilities {
        val clearKey = runCatching { MediaDrm.isCryptoSchemeSupported(C.CLEARKEY_UUID) }.getOrDefault(false)
        if (!runCatching { MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID) }.getOrDefault(false)) {
            return DrmCapabilities(false, null, null, null, null, clearKey)
        }
        var drm: MediaDrm? = null
        return try {
            drm = MediaDrm(C.WIDEVINE_UUID)
            DrmCapabilities(
                widevineSupported = true,
                widevineSecurityLevel = runCatching { drm.getPropertyString("securityLevel") }.getOrNull(),
                hdcpLevel = if (Build.VERSION.SDK_INT >= 28) runCatching { hdcpName(drm.connectedHdcpLevel) }.getOrNull() else null,
                maxHdcpLevel = if (Build.VERSION.SDK_INT >= 28) runCatching { hdcpName(drm.maxHdcpLevel) }.getOrNull() else null,
                widevineVersion = runCatching { drm.getPropertyString(MediaDrm.PROPERTY_VERSION) }.getOrNull(),
                clearKeySupported = clearKey,
            )
        } catch (e: Exception) {
            DrmCapabilities(true, null, null, null, null, clearKey, error = e.javaClass.simpleName)
        } finally {
            drm?.close()
        }
    }

    private fun hdcpName(level: Int) = when (level) {
        MediaDrm.HDCP_NONE -> "None"
        MediaDrm.HDCP_V1 -> "1.x"
        MediaDrm.HDCP_V2 -> "2.0"
        MediaDrm.HDCP_V2_1 -> "2.1"
        MediaDrm.HDCP_V2_2 -> "2.2"
        MediaDrm.HDCP_V2_3 -> "2.3"
        MediaDrm.HDCP_NO_DIGITAL_OUTPUT -> "No digital output"
        else -> "Unknown ($level)"
    }
}
