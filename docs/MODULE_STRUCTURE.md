# Module structure

| Module | Type | Responsibility |
|---|---|---|
| `app` | Android app | Shell, Nav3 entry wiring, flavours (`mock`, `remote`), Application (Hilt, WorkManager, Coil), PiP host |
| `build-logic` | Included build | Convention plugins: `streamforge.android.{application,library,library.compose,feature}`, `streamforge.jvm.library`, `streamforge.hilt`, `streamforge.room` |
| `benchmarks` | `com.android.test` | Baseline Profile generator, startup and scroll macrobenchmarks |
| `core:common` | JVM | Dispatcher/scope qualifiers, `Clock`, coroutine helpers |
| `core:model` | JVM | Domain models, `DomainError`, `DataResult` |
| `core:domain` | JVM | Repository interfaces, platform interfaces (`NetworkMonitor`, `SessionEvents`, `DevControls`), use cases |
| `core:analytics` | JVM | QoE event model, `QoeCalculator`, `QoeAggregate`, `QoeRepository` contract |
| `core:playback:api` | Android lib | `PlaybackEngine`, `PlaybackSnapshot`, `PlaybackStateMachine`, `RecoveryPolicy`, `DeviceMediaInfo` |
| `core:playback:media3` | Android lib | `PlaybackService`, `PlaybackCoordinator`, `MediaControllerPlaybackEngine`, `PreloadAwarePlayer`, `MediaInfrastructure`, DRM, `QoeCollector` |
| `core:downloads` | Android lib | `StreamForgeDownloadService`, `DownloadRepositoryImpl`, expiry worker, lifecycle observer |
| `core:network` | Android lib | Retrofit API + DTOs, `apiCall` error mapping, `AuthInterceptor`, `TokenRefresher`, connectivity |
| `core:security` | Android lib | Tink/Keystore `EncryptedTokenStore`, `LogRedaction` |
| `core:database` | Android lib | Room database, entities, DAOs, exported schema |
| `core:datastore` | Android lib | User preferences (active profile, settings, recent searches) |
| `core:data` | Android lib | Repository implementations, mappers, WorkManager sync |
| `core:mockbackend` | Android lib | In-process backend: router, state, fault injection, artwork CDN, `DevControls` |
| `core:designsystem` | Compose lib | Forge theme, tokens, components, icons, Roborazzi goldens |
| `core:ui` | Compose lib | Shared composables (cards, rails, avatar, image), `PipHost` |
| `core:navigation` | Compose lib | `NavKey`s, `Navigator` |
| `core:testing` | Android lib (tests only) | Fakes (repositories, `FakePlaybackEngine`), `TestData`, `MainDispatcherRule` |
| `feature:*` | Compose libs | auth, profiles, home, search, details, player, downloads, mylist, settings, devtools |

## Dependency rules
Enforced by `verifyModuleGraph` — see `ARCHITECTURE.md#boundary-enforcement`.

## Test runners per module type
Pure JVM → JUnit Jupiter 6. Android → JUnit 4 (+ Robolectric `@Config(sdk = [35])`). See D6.
