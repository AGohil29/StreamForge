# StreamForge

A premium Android video-streaming app built as a Senior/Staff engineering portfolio, with the depth concentrated
in the **playback platform**: a MediaSessionService-owned ExoPlayer driven through a MediaController, a pure
playback state machine with recovery, Media3 preloading, Widevine/ClearKey DRM (online and offline), offline
downloads with Android 15 foreground-service limits handled, and a QoE pipeline with an on-device dashboard.

Kotlin · Jetpack Compose · Material 3 · Navigation 3 · Hilt · Media3 1.11 · Room · Paging 3 · WorkManager ·
Retrofit/OkHttp · Coil 3 · Tink · Baseline Profiles · Macrobenchmark · Robolectric · Roborazzi.

## Run it
Requirements: Android Studio (Otter or newer), JDK 21 (the Gradle daemon is pinned to 21 via
`gradle/gradle-daemon-jvm.properties`), Android SDK platform 37.

```bash
./gradlew :app:installMockDebug
```

Sign in with **Use demo account** (mock backend; credentials `demo@streamforge.dev` / `streamforge-demo` exist only
inside the mock). Playback uses public third-party test streams and needs internet.

| Task | Command |
|---|---|
| Unit + Robolectric + screenshot tests | `./gradlew testDebugUnitTest test verifyRoborazziDebug` |
| Module-boundary check | `./gradlew verifyModuleGraph` |
| End-to-end on a device/emulator | `./gradlew :app:connectedMockDebugAndroidTest` |
| Baseline Profile | `./gradlew :app:generateMockReleaseBaselineProfile` |
| Startup/scroll benchmarks | `./gradlew :benchmarks:connectedMockBenchmarkReleaseAndroidTest` |
| Remote flavour | `./gradlew :app:assembleRemoteRelease -PstreamforgeApiBaseUrl=https://… [-PstreamforgeApiPins=sha256/…,sha256/…]` |

## Documentation
| Doc | Contents |
|---|---|
| [PRD](docs/PRD.md) | Requirements and targets |
| [Architecture](docs/ARCHITECTURE.md) · [Modules](docs/MODULE_STRUCTURE.md) · [Data flow](docs/DATA_FLOW.md) | Structure and flows |
| [Playback engine](docs/PLAYBACK_ENGINE.md) · [Test streams](docs/PLAYBACK_TEST_CATALOGUE.md) | Service/controller design, state machine, DRM, downloads, QoE |
| [Mock backend](docs/MOCK_BACKEND.md) | API contract, fault injection, switching to a real API |
| [Security](docs/SECURITY.md) · [Performance](docs/PERFORMANCE.md) · [Testing](docs/TESTING.md) | Evidence-backed |
| [Engineering decisions](docs/ENGINEERING_DECISIONS.md) | ADRs and every deviation, incl. bugs found on-device |
| [Implementation status](docs/IMPLEMENTATION_STATUS.md) | Honest per-feature status |
| [Interview guide](docs/INTERVIEW_GUIDE.md) | Demo script and answers tied to code |

## Licence
Code: Apache-2.0 (`LICENSE`). Open movies by the Blender Foundation (CC BY) and third-party test streams keep their
own licences — see [THIRD_PARTY_NOTICES](docs/THIRD_PARTY_NOTICES.md). All artwork in the app is generated.
