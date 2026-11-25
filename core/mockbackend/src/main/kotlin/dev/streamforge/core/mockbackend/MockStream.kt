package dev.streamforge.core.mockbackend

import dev.streamforge.core.network.dto.DrmDto
import dev.streamforge.core.network.dto.MarkersDto

/**
 * Third-party test streams, referenced by URL only (never redistributed). Each was HTTP-checked on
 * 2026-11-26; playback verification status lives in docs/PLAYBACK_TEST_CATALOGUE.md.
 * [isDemo] = the stream is not the title's own film; the UI labels it "Demo stream".
 */
enum class MockStream(
    val url: String,
    val format: String,
    val label: String,
    val drm: DrmDto = DrmDto("NONE"),
    val markers: MarkersDto = MarkersDto(),
    val offlineAllowed: Boolean = true,
) {
    BBB_DASH(
        "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd",
        "DASH",
        "Big Buck Bunny · Akamai DASH ladder (CC BY 3.0, Blender Foundation)",
    ),
    BBB_HLS(
        "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
        "HLS",
        "Big Buck Bunny · Mux HLS ladder (CC BY 3.0, Blender Foundation)",
        // Mock markers (approximate, set by this demo backend — not from the film's metadata).
        markers = MarkersDto(introStartMs = 2_000, introEndMs = 24_000, creditsStartMs = 546_000),
    ),
    SINTEL_DASH(
        "https://storage.googleapis.com/shaka-demo-assets/sintel/dash.mpd",
        "DASH",
        "Sintel · Shaka demo DASH (CC BY 3.0, Blender Foundation)",
    ),
    TOS_HLS(
        "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
        "HLS",
        "Tears of Steel · Unified Streaming HLS, multi-language subtitles (CC BY 3.0)",
        markers = MarkersDto(introStartMs = 2_000, introEndMs = 20_000, creditsStartMs = 670_000),
    ),
    TOS_DASH(
        "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.mpd",
        "DASH",
        "Tears of Steel · Unified Streaming DASH (CC BY 3.0)",
    ),
    APPLE_ADVANCED_HLS(
        "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
        "HLS",
        "Apple advanced HLS example · fMP4, alternate audio, WebVTT + CEA-608",
    ),
    DASH_IF_SWITCHING(
        "https://dash.akamaized.net/dash264/TestCasesIOP33/adapatationSetSwitching/5/manifest.mpd",
        "DASH",
        "DASH-IF test vector · adaptation set switching",
    ),
    PROGRESSIVE_MP4(
        "https://storage.googleapis.com/exoplayer-test-media-1/mp4/android-screens-10s.mp4",
        "PROGRESSIVE",
        "ExoPlayer test media · progressive MP4 (10 s)",
    ),
    WIDEVINE_TOS(
        "https://storage.googleapis.com/wvmedia/cenc/h264/tears/tears.mpd",
        "DASH",
        "Tears of Steel · Widevine CENC, Google UAT test licence server",
        drm = DrmDto("WIDEVINE", licenseUrl = "https://proxy.uat.widevine.com/proxy?video_id=2015_tears&provider=widevine_test"),
    ),
    WIDEVINE_SINTEL(
        "https://storage.googleapis.com/shaka-demo-assets/sintel-widevine/dash.mpd",
        "DASH",
        "Sintel · Widevine, Shaka test licence proxy",
        drm = DrmDto("WIDEVINE", licenseUrl = "https://cwip-shaka-proxy.appspot.com/no_auth"),
        offlineAllowed = false,
    ),
    CLEARKEY_DASHIF(
        "https://media.axprod.net/TestVectors/v7-MultiDRM-SingleKey/Manifest_1080p_ClearKey.mpd",
        "DASH",
        "Tears of Steel · DASH-IF/Axinom test vector v7 · ClearKey (CENC), keys from the entitlement API (CC BY 3.0)",
        // Public test key published with the DASH-IF/Axinom test vectors (also in the dash.js samples).
        drm = DrmDto("CLEARKEY", clearKeys = mapOf("9eb4050de44b4802932e27d75083e266" to "166634c675823c235a4a9446fad52e4d")),
    ),
}
