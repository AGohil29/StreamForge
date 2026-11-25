# Playback test catalogue

Streams are referenced by URL and played from their original hosts; none are redistributed.
"HTTP-checked" = manifest returned 200/206 with a range request on 2026-11-26.
"Played" = rendered frames in StreamForge on the **Pixel 8 Pro emulator, API 36 (Google Play image, host GPU)** on 2026-11-26.
Physical-device results: **not yet collected** (device not connected during this session).

| Stream (`MockStream`) | Format | Exercises | HTTP-checked | Played (emulator) | Notes |
|---|---|---|---|---|---|
| `SINTEL_DASH` — Shaka demo Sintel | DASH (VP9) | ABR ladder, preload hand-off | ✅ | ✅ 1280×546 → 1920×818 ABR up-switch, TTFF 1680 ms (preloaded) | Network loss → wait → auto-recovery verified |
| `TOS_HLS` — Unified Streaming Tears of Steel | HLS | multi-language subtitles, episodes | ✅ | not yet individually verified | |
| `TOS_DASH` — Unified Streaming Tears of Steel | DASH | subtitles (Subtitles Lab) | ✅ | not yet individually verified | |
| `BBB_DASH` — Akamai Big Buck Bunny | DASH | ABR ladder | ✅ | not yet individually verified | |
| `BBB_HLS` — Mux Big Buck Bunny | HLS | episodes, mock markers | ✅ | not yet individually verified | |
| `APPLE_ADVANCED_HLS` | HLS fMP4 | alternate audio, WebVTT, CEA-608 | ✅ | not yet individually verified | Apple synthetic test pattern |
| `DASH_IF_SWITCHING` | DASH | adaptation-set switching | ✅ | not yet individually verified | |
| `PROGRESSIVE_MP4` | MP4 | progressive / completion | ✅ | not yet individually verified | |
| `WIDEVINE_TOS` — Google Widevine test content + UAT licence proxy | DASH CENC | Widevine online, offline licence | ✅ | ✅ Widevine **L3**, 1920×856, TTFF 2488 ms; **offline licence issued; played in airplane mode** (854×380, TTFF 430 ms) | Emulator keybox falls back to L3 |
| `WIDEVINE_SINTEL` — Shaka Sintel + Shaka proxy | DASH CENC | second Widevine path | ✅ | not yet verified | offline disallowed by our entitlement |
| `CLEARKEY_DASHIF` — DASH-IF/Axinom v7 Tears of Steel | DASH CENC | ClearKey with locally supplied keys | ✅ | ✅ 1920×1080 H.264, TTFF 3482 ms; screenshots black (FLAG_SECURE working) | |

## Excluded
| Stream | Reason |
|---|---|
| Shaka "Angel One" (clear, HLS, ClearKey) | Commercial TV footage — not openly licensed (D17). |
| Bitmovin Sintel / art-of-motion, `gtv-videos-bucket` BBB | HTTP 403 on 2026-11-26. |
