# Playback engine

## Ownership and binding (ADR-02)
```
PlayerRoute (Compose) ── PlayerViewModel ── PlaybackEngine (core:playback:api)
                                              │ MediaControllerPlaybackEngine
                                              │  • commands → MediaController (same path as notification/Bluetooth)
                                              │  • telemetry ← PlaybackCoordinator.state (in-process StateFlow)
PlaybackService : MediaSessionService ────────┘
  MediaSession(PreloadAwarePlayer(ExoPlayer))      ← SessionCallback.onSetMediaItems resolves ids → MediaItems
  PlaybackCoordinator: state machine, recovery, QoE, progress, network policy (main thread)
PlaybackComponents: one DefaultPreloadManager.Builder → preload manager + players (shared LoadControl/BandwidthMeter/renderers)
```
Files: `core/playback/media3/src/main/kotlin/dev/streamforge/core/playback/media3/`
`PlaybackService.kt`, `MediaControllerPlaybackEngine.kt`, `PlaybackCoordinator.kt`, `PlaybackComponents.kt`,
`MediaInfrastructure.kt`, `MediaItemFactory.kt`, `PlaybackErrorMapper.kt`, `QoeCollector.kt`, `PreloadCoordinatorImpl.kt`.

### Why commands via MediaController but telemetry in-process
The controller protocol carries transport state but has no channel for our state-machine phase, decoder name,
DRM security level or QoE. The app and service share a process (ADR-08), so the engine reads
`PlaybackCoordinator.state` directly while still issuing every command through the session — our UI behaves
exactly like any external controller.

### Controllers only send ids (D1)
`engine.load(contentId)` sends `MediaItem(mediaId = contentId)`. `SessionCallback.onSetMediaItems` resolves it via
`PlaybackRepository` (entitlement API, or the stored spec when offline) into a full item (URI, MIME, DRM, subtitles,
metadata). The session never trusts URIs from controllers.

## Lifecycle matrix (verified on the Pixel 8 Pro emulator unless noted)
| Event | Behaviour | Verified |
|---|---|---|
| Open player | Controller binds → service `onCreate` builds player → `onSetMediaItems` → FGS (`mediaPlayback`) when playing | ✅ |
| Rotation / fold / resize | Activity handles config change (D11); Compose re-lays out; `NavDisplay` stays put (D15) | ✅ rotation into forced landscape |
| Activity recreation | Player untouched (in service); `PlayerSurface` re-attaches | covered by design; not separately exercised |
| Home while playing | PiP auto-enters (API 31+; `onUserLeaveHint` on 26–30); video capped to PiP height | ✅ API 36 (`mode=pinned`, session PLAYING) |
| Home while paused | `onStop` → pause; no PiP | ✅ |
| Process death | Nav3 restores `PlayerKey`; `SavedStateHandle` restores content + position; reload | ✅ SIGKILL via `run-as kill -9`, resumed at saved 733 s |
| Leave player | VM `onCleared` → pause + disconnect → service stops (`onDisconnected`, D18); coordinator clears state (D20) | ✅ |
| Task swiped away | `onTaskRemoved` → `pauseAllPlayersAndStopSelf()` | not exercised |

## State machine and recovery
`PlaybackStateMachine` (pure reducer, `core:playback:api`) — phases: Idle, Connecting, Preparing, Buffering(initial),
Playing, Paused, Ended, Recovering(attempt, category), WaitingForNetwork, Failed, Released.
`RecoveryPolicy` maps `PlaybackErrorCategory` → retry/backoff/refresh-URL/cap-resolution or fail (budget 5 per session).
Chunk-level retries happen first in `StreamForgeLoadErrorPolicy` (3 retries, ≤ 2 s backoff).

| Category (from `PlaybackErrorMapper`) | Recovery |
|---|---|
| NETWORK | backoff 1→2→4→8 s; offline → `WaitingForNetwork`, re-prepare at last position when the network returns |
| HTTP_EXPIRED_URL (401/403/410) | re-resolve playback URL once, re-prepare |
| HTTP_SERVER (5xx) | backoff, ≤ 3 |
| DRM_LICENSE_AUTH / DRM_PROVISIONING | re-resolve once |
| DRM_SECURITY_LEVEL / DECODER | cap to 960×540 once (decoder fallback is always enabled) |
| PARSING / ENTITLEMENT | fail with message |

**Verified on emulator:** Wi-Fi + data off mid-playback → `ERROR_CODE_IO_NETWORK_CONNECTION_FAILED` → NETWORK →
`WaitingForNetwork` ("Waiting for connection…") → network on → Buffering → Playing in ~6 s without user action.

## ABR, buffering, tracks
- Buffers: min 30 s / max 60 s / 1.5 s to start / 3 s after rebuffer (`PlaybackComponents.loadControl`).
- Cellular + profile data saver → `maxVideoBitrate = 1.5 Mbps`; PiP → max height = window height.
- Profile preferences seed preferred audio/text languages; user choices persist back to the profile.
- Observed ABR on emulator (Sintel DASH): 1280×546 @1.1 Mbps at start → 1920×818 @2.1 Mbps.

## Preloading (D1)
`PreloadCoordinatorImpl` resolves candidates through the coordinator's cache (so items are equal), adds them to the
`DefaultPreloadManager` with rank (0 → 5 s buffered, 1 → tracks selected, else prepared). `PreloadAwarePlayer`
uses `preloadManager.getMediaSource(item)` when available. The playing item is never evicted.
**Verified:** Home hero → Play logged `Source for sintel preloaded=true`; TTFF 1680 ms (emulator).

## DRM
- **Widevine**: `DefaultDrmSessionManagerProvider` over OkHttp; licence URL/headers from the playback API.
  **Verified on emulator: L3, Google UAT licence server, online playback.**
- **Offline Widevine**: `OfflineLicenseHelper.newWidevineInstance(...).downloadLicense(format)` during download →
  `keySetId` stored in Room → `MediaItem.DrmConfiguration.setKeySetId`. **Verified on emulator: the UAT server issued
  an Offline licence (CDM `license_type = Offline`, `AddKey` succeeded); playback with Wi-Fi and data off succeeded.**
- **ClearKey**: keys arrive from the entitlement API, converted to a W3C JWK set (`MediaItemFactory.clearKeyJson`) and
  applied with `LocalMediaDrmCallback`. **Verified on emulator.**
- `FLAG_SECURE` while DRM content plays (screenshots of ClearKey playback were black — expected).
- Not possible here: production licence servers, L1 behaviour (emulator is L3), HDCP enforcement.

## Downloads
`DownloadRepositoryImpl` + `StreamForgeDownloadService` (`core:downloads`).
- Start (foreground UI only): authorize → resolve spec → storage check → `DownloadHelper` with quality-capped track
  selection → optional offline licence → Room record (incl. playback spec JSON) → `DownloadService.sendAddDownload`.
- Media3 `DownloadIndex` = truth for bytes/state; Room = business metadata; `reconcile()` at startup.
- Completed downloads play with their stream keys from the cache, online or offline (D19).
- Android 15 timeout: `onTimeout` → pause all + flag → resume on next foreground (D4). Not exercised on device
  (requires `device_config` time-limit override; see TESTING.md).
- Expiry: 30 days stored / 48 h after first play; `DownloadExpiryWorker` daily.
- **Verified on emulator:** Widevine title (Standard quality) downloaded 0 → 100% in ~60 s; played offline.

## QoE
See `core/analytics/.../QoeCalculator.kt`. Definitions:
TTFF = play request → first rendered frame · EBVS = user exit before first frame without fatal error · VSF/VPF = fatal
error before/after first frame · rebuffer = buffering after first frame not caused by seek · rebuffer ratio =
rebuffer / (playing + rebuffer) · time-weighted bitrate = Σ(bitrate × playing time)/Σ playing time ·
up/down switches by rendered video height · dropped-frame ratio from decoder counters.
Every session stores provenance (device, emulator flag, build type, network, fault injection, DRM).
The dev dashboard separates "physical device, no faults" from "all sessions".
