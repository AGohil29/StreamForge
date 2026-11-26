# Testing

## Layers
| Layer | Where | Runner | What it proves |
|---|---|---|---|
| Pure JVM | `core:analytics`, `core:domain`, `core:model` | JUnit Jupiter 6 | QoE math against hand-computed fixtures |
| State machine | `core:playback:api` | JUnit 4 (JVM) | Every recovery transition, retry budget, network wait, release semantics |
| Deterministic Media3 | `core:playback:media3` (`DeterministicPlaybackTest`) | Robolectric + `TestExoPlayerBuilder`/`FakeMediaSource` | Preload hand-off, factory fallback, real ExoPlayer IO error → recovery → Playing, HTTP→category mapping, MediaItem determinism, ClearKey JWK |
| Network | `core:network` | JUnit 4 + MockWebServer/okhttp-tls | 20 concurrent 401s → 1 refresh; refresh rejection ends session; interceptor-backend regression (D14); error mapping; certificate pinning incl. rotation |
| Mock backend contract | `core:mockbackend` | JUnit 4 | Token TTL + refresh rotation, server-side kids filtering, paging, profile limits, episode chaining/markers |
| Data integration | `core:data` (`CatalogRepositoryIntegrationTest`) | Robolectric + in-memory Room + MockWebServer + real Retrofit | SWR TTL, stale cache on failure, RemoteMediator paging + maturity filter |
| ViewModels | `feature:auth`, `feature:details`, `feature:player` | JUnit 4 + fakes (`core:testing`) | Validation & error copy, resume rules, restore after process death, next-episode countdown/cancel, preference persistence |
| Compose UI (JVM) | `feature:auth` (`LoginScreenTest`) | Robolectric | Rendering + callbacks |
| Screenshots | `core:designsystem` | Roborazzi (golden committed) | Caught a real bug: invisible title in the message state |
| Security | `core:security` | JUnit 4 | Log redaction |
| End-to-end | `app/src/androidTest` (`EndToEndPlaybackTest`) | Emulator | Real app: login → profile → Home → play Sintel; position advances |
| Performance | `benchmarks` | Macrobenchmark | Startup (none vs Baseline Profile), home scroll |

Robolectric tests pin `@Config(sdk = [35])` (Robolectric 4.18 is incomplete for API 37 — D6).

## Results (this session)
See the final report in `IMPLEMENTATION_STATUS.md` and the commit history for exact counts; every number below was
produced by running the command shown.

| Command | Result |
|---|---|
| `./gradlew testDebugUnitTest test` | **55 tests in 16 suites, 0 failures** |
| `./gradlew verifyRoborazziDebug` | passed (1 golden) |
| `./gradlew :app:lintMockDebug` | 0 errors, 4 warnings |
| `./gradlew verifyModuleGraph` | 144 edges, 0 violations |
| `./gradlew :app:connectedMockDebugAndroidTest` (Pixel 8 Pro emulator, API 36) | 1 test, 0 failures |
| `./gradlew :app:connectedMockDebugAndroidTest` (**moto g37 power, Android 16**) | 1 test, 0 failures |

## Manual device protocol
| Scenario | How | Emulator result | moto g37 power result |
|---|---|---|---|
| Network loss mid-playback | `adb shell svc wifi disable; svc data disable`, seek past buffer, re-enable | WaitingForNetwork → auto-recovery ~6 s | WaitingForNetwork → Playing ~4 s after Wi-Fi back |
| PiP | Home while playing | Pinned task, session PLAYING | Pinned task, session PLAYING |
| Process death | pause, Home, `adb shell run-as dev.streamforge kill -9 <pid>`, relaunch | Restored player at saved position | Paused at 732.9 s → restored, resumed from saved position |
| Offline DRM | download Widevine title, airplane mode, play | Played offline (L3) | Played offline (**L1**, secure decoder), TTFF 1083 ms |
| Android 15 FGS timeout | `adb shell device_config put activity_manager data_sync_fgs_timeout_duration 60000` (+ `fgs_type_timeout`), start a large download | **Not run** | **Not run** |
