# Implementation status

Legend: **COMPLETE** (implemented and verified as stated) · **PARTIALLY COMPLETE** · **MOCKED** · **BLOCKED** · **NOT IMPLEMENTED**.
"Verified" means on the Pixel 8 Pro emulator (API 36) unless stated. **Device** = moto g37 power (MediaTek MT6835, Android 16).

## Product features
| Feature | Status | Evidence / notes |
|---|---|---|
| Email/password + demo login, validation | COMPLETE | Emulator; `LoginViewModelTest`, `LoginScreenTest` |
| Encrypted session persistence | COMPLETE | Session survived relaunch/reinstall-less restarts on emulator |
| Single-flight + proactive token refresh | COMPLETE | `TokenRefreshConcurrencyTest`, `InterceptorBackendRefreshTest`; refresh observed on device logs after process restart |
| Session expiry → login with message | COMPLETE (unit) | `LoginViewModelTest`; not exercised end-to-end on device |
| Backend (auth, catalogue, entitlement, sync) | MOCKED | In-process interceptor backend; `remote` flavour builds against a configurable URL |
| Profiles (≤ 5, picker, create/edit/delete) | COMPLETE | Picker verified on emulator; limits in `MockBackendTest` |
| Kids filtering | COMPLETE (tests) | `MockBackendTest`, `CatalogRepositoryIntegrationTest`; not yet demoed on device |
| Profile PIN | NOT IMPLEMENTED | Out of scope (documented gap) |
| Home (hero, rows, continue watching, SWR, offline) | COMPLETE | Emulator; `CatalogRepositoryIntegrationTest` |
| Search (debounce, filters, paging, recent) | COMPLETE | Emulator search used for navigation; RemoteMediator test |
| Details (series/episodes, resume rule, watchlist, related, download) | COMPLETE | Emulator; `PlayActionTest` |
| Watchlist / history sync with rollback | PARTIALLY COMPLETE | Implemented; worker rollback not covered by a test |
| HLS/DASH ABR playback | COMPLETE | Sintel DASH, Widevine/ClearKey DASH played; HLS streams HTTP-checked, HLS playback via episodes not separately verified |
| Quality / audio / subtitle / speed selection | PARTIALLY COMPLETE | Implemented; tracks sheet opened on device; per-language switching not visually verified |
| Seek, double-tap seek | COMPLETE | Emulator |
| Brightness/volume gestures | NOT IMPLEMENTED | Dropped for time |
| Buffering / error / retry / recovery | COMPLETE | Real network loss → auto recovery on emulator and device (~4 s); `DeterministicPlaybackTest`, `PlaybackStateMachineTest` |
| Resume / progress persistence | COMPLETE | Process-death (SIGKILL) restore verified on emulator and device |
| Picture-in-Picture | COMPLETE | Auto-enter verified on emulator and device (API 36); API 26–30 path not tested |
| MediaSession / system controls | COMPLETE | Media key pause verified via `KEYCODE_MEDIA_PAUSE` |
| Skip intro / next-episode countdown | PARTIALLY COMPLETE | Skip-intro button shown on device; countdown covered by `PlayerViewModelTest`; markers are mock values |
| Preloading (Media3 PreloadManager) | COMPLETE | `preloaded=true` on emulator and device (TTFF 475 ms on device); `DeterministicPlaybackTest` |
| Stats for nerds | COMPLETE | Emulator screenshots |
| Widevine online | COMPLETE | L3 on emulator via Google UAT |
| Widevine offline licence | COMPLETE | Emulator (L3) **and device (L1)**: offline licence issued, playback with Wi-Fi + data off |
| ClearKey | COMPLETE | Emulator; JWK conversion test |
| Widevine L1 (hardware secure decode) | COMPLETE | Device: `Widevine L1`, `c2.mtk.avc.decoder.secure` |
| Production DRM licence server | BLOCKED | No production licence server or credentials |
| FLAG_SECURE for DRM | COMPLETE | Black screenshots during DRM playback |
| Downloads: start/progress/pause/resume/remove/retry | PARTIALLY COMPLETE | Start → 100% and offline play verified on emulator and device; pause/resume/retry UI implemented but not exercised |
| Downloads: Android 15 dataSync timeout | PARTIALLY COMPLETE | Implemented (`onTimeout`); not exercised (needs `device_config` override) |
| Downloads: expiry sweep | PARTIALLY COMPLETE | Implemented; not tested with a forced clock |
| Downloads: reboot recovery | NOT VERIFIED | Relies on Media3 + WorkManagerScheduler; not exercised |
| QoE events, calculator, dashboard, export | COMPLETE | `QoeCalculatorTest`; dashboard implemented; export via share sheet not exercised on device |
| Dev tools fault injection | COMPLETE | Implemented; media fault path equivalent to the real network-loss test |
| Adaptive layouts (rail ≥ 600 dp) | PARTIALLY COMPLETE | Rail implemented; not verified on the Fold/tablet emulator |
| Android 17 large-screen behaviour | BLOCKED | API 37 system image not installed (needs approval to download) |
| Blender film stills as artwork | NOT IMPLEMENTED | Procedural artwork instead (D7) |
| Initial-bitrate seeding per network | NOT IMPLEMENTED | D21 |

## Engineering
| Item | Status |
|---|---|
| Multi-module + convention plugins + `verifyModuleGraph` | COMPLETE (143 edges, 0 violations) |
| Baseline Profile generation | COMPLETE (generated on emulator; see PERFORMANCE.md) |
| Macrobenchmarks | COMPLETE (emulator + device; see PERFORMANCE.md) |
| CI workflows | COMPLETE as files; **never executed** (requires push) |
| Physical device validation | PARTIALLY COMPLETE — protocol in TESTING.md run on the moto g37 power; ClearKey, HLS titles and track switching not re-run on device |
