# Interview guide

Every answer points to code that exists in this repository. Paths are relative to the repo root; `M3` =
`core/playback/media3/src/main/kotlin/dev/streamforge/core/playback/media3/`.

## 12-minute live demo
1. Cold start → demo login → profile picker → switch to **Kids** (only U/7+ titles; server + DAO filtering).
2. Back to adult profile → Home. Hero is preloaded → **Play** → open **Stats for nerds** (TTFF, bitrate, decoder, DRM).
3. Rotate / Home → **PiP** → return.
4. Audio & subtitles sheet (Apple HLS Lab / Subtitles Lab), quality override, speed.
5. Turn Wi-Fi off mid-playback (or Dev tools → *Fail all media requests*) and seek ahead → "Waiting for connection…" →
   network back → automatic recovery. Show the session in the **QoE dashboard**.
6. Dev tools → token TTL 30 s or "Revoke next 20 calls" → navigate → refresh counter increments **once**.
7. Download the Widevine title → airplane mode → play offline (offline licence).
8. Break a module rule (add `implementation(projects.feature.home)` to `feature/search`) → `./gradlew verifyModuleGraph` fails.

## The 15 questions

**1. Why modular?** Ownership boundaries, build parallelism and testability: features compile against
`core:domain` + `core:playback:api` only, so `feature/player` UI tests use `FakePlaybackEngine`
(`core/testing/.../FakePlaybackEngine.kt`). Convention plugins in `build-logic/` keep module setup to 3–5 lines.

**2. How are boundaries enforced?** `verifyModuleGraph` in the root `build.gradle.kts` inspects every project dependency
edge per configuration (143 edges today) and fails on forbidden edges; the mock backend may only appear on `mock*`
configurations. Navigation between features uses `NavKey`s in `core/navigation/.../Keys.kt`.

**3. How does playback survive configuration changes?** The ExoPlayer lives in `M3/PlaybackService.kt`, not the
activity. `MainActivity` handles orientation/size config changes itself (D11), and the shell keeps `NavDisplay` in a
stable composition position (D15 — a real bug found on-device: moving it cleared entry ViewModels and restarted the player).

**4. How is playback restored after process death?** Nav3 saves the back stack (`@Serializable PlayerKey`).
`PlayerViewModel` writes content id + position to `SavedStateHandle` and reloads with them
(`feature/player/.../PlayerViewModel.kt`; test `PlayerViewModelTest`). Verified with `kill -9` on the emulator.
The coordinator also falls back to the Room progress when no position is given.

**5. How does network switching affect playback?** `ConnectivityNetworkMonitor` feeds the coordinator:
NetworkLost/Available events drive `WaitingForNetwork` → re-prepare at last position; cellular + data saver caps
`maxVideoBitrate` (`M3/PlaybackCoordinator.applyNetworkPolicy`). ExoPlayer's bandwidth meter resets its estimate
on network-type change.

**6. Concurrent token refresh?** `core/network/.../auth/TokenRefresher.kt`: OkHttp threads block, so a monitor lock;
inside it, compare the stale token with the stored one — if it changed, reuse; else one refresh. Proactive refresh
30 s before expiry; reactive refresh in `AuthInterceptor`. Why not an `Authenticator`? It only sees network-layer
responses; our in-process backend answers at the application layer (D14). Tests: 20 concurrent 401s → exactly 1 refresh.

**7. How do downloads survive process death?** Media3's `DownloadIndex` (SQLite) persists state and progress;
`DownloadService` restarts via `WorkManagerScheduler` when requirements are met; Room keeps business metadata;
`reconcile()` aligns both at startup. Android 15 dataSync budget → `onTimeout` pauses and resumes on foreground (D4).

**8. How does ABR work?** `AdaptiveTrackSelection` picks renditions from bandwidth estimates and buffer health within
constraints we set: viewport, PiP height, cellular cap, user override (`TrackSelectionOverride`). Observed on the
emulator: 1280×546 → 1920×818 within a minute (Stats for nerds).

**9. How does DRM work?** `MediaItem.DrmConfiguration` from the entitlement API → `DrmSessionManagerProvider`
(`M3/MediaInfrastructure.kt`): Widevine via HTTP licence callback; ClearKey via `LocalMediaDrmCallback` with keys
from the API; offline: `OfflineLicenseHelper` → `keySetId` → `setKeySetId`. Verified: Widevine **L1** online + offline on the
moto g37 power (`c2.mtk.avc.decoder.secure`), L3 on the emulator, ClearKey on the emulator. Security levels: L1 = TEE decode (HD allowed by typical policies), L3 = software (often SD-capped). Our
`DRM_SECURITY_LEVEL` recovery caps to 540p.

**10. How are QoE metrics calculated?** Pure fold over monotonic events: `core/analytics/.../QoeCalculator.kt`.
Seek-buffering is excluded from rebuffering; buffering before the first frame is startup. Tests use hand-computed
fixtures (`QoeCalculatorTest`). Provenance on every session; the dashboard separates real-device/no-fault sessions.

**11. Compose recomposition?** Immutable UI state, stability config for collections (`compose_stability.conf`),
`LazyRow/LazyColumn` with stable keys + `contentType`, shimmer animates in the draw phase, positions polled at
500 ms into a single StateFlow. Measure with `-PcomposeReports=true` (compiler reports) and Layout Inspector counts.

**12. Memory leaks?** Player owned by the service and released in `onDestroy`; controller released on ViewModel
clear; surfaces via `ContentFrame`; LeakCanary in debug; `StrictMode` leaked-closable/activity detection in debug.

**13. Poor networks?** Chunk retries (`StreamForgeLoadErrorPolicy`) → recovery policy with backoff → wait-for-network;
API: SWR cache keeps the UI usable, errors map to `DomainError` with friendly messages; fault injection proves it.

**14. Millions of users?** Server-driven rows, CDN signed URLs (recovery already refreshes on 403/410), QoE outbox
batching to an analytics pipeline, feature flags, staged rollouts, Baseline Profiles for startup at scale.

**15. Multiple teams?** Discovery / Playback Platform / Identity / Client Platform along module seams (ARCHITECTURE.md);
`core:playback:api` is the contract; CODEOWNERS per module; module-graph check prevents coupling creep.

## Honest limitations to state up front
Device validation is on one budget phone (moto g37 power, Android 16, Widevine L1) plus the Pixel 8 Pro emulator;
Android 17 large-screen rules untested (no API 37 image); the Android 15 FGS timeout path has not been triggered;
initial-bitrate seeding not implemented; procedural artwork instead of film stills.
