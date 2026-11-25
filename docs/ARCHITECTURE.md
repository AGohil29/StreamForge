# Architecture

StreamForge is a single-activity, single-process, multi-module Android app. The playback platform is the
centre of gravity; discovery, identity and offline features are built around it.

```
┌──────────────────────────────── app ────────────────────────────────┐
│ MainActivity (PipHost) · StreamForgeApp (Nav3 shell, auth gate)     │
│ mock / remote flavours · Hilt graph · Coil + WorkManager wiring     │
└───────────────┬─────────────────────────────────────────────────────┘
                │ NavKeys (core:navigation) — features never depend on features
 feature:auth  profiles  home  search  details  player  downloads  mylist  settings  devtools
                │ ViewModels → domain interfaces / PlaybackEngine
 core:domain (repository interfaces, use cases — pure Kotlin)  core:playback:api (engine contract, state machine)
                ▲                                                ▲
 core:data (repositories, sync workers) ─────────── core:playback:media3 (service, session, ExoPlayer, preload, QoE)
   ├ core:network (Retrofit, auth, error mapping) ── core:security (Tink token store, log redaction)
   ├ core:database (Room)   ├ core:datastore        core:downloads (DownloadService, offline licences, expiry)
   └ core:mockbackend (mock flavour only: interceptor backend, fault injection, artwork CDN)
 core:analytics (QoE events + calculator, pure Kotlin) · core:designsystem · core:ui · core:common · core:model · core:testing
```

## Layers
- **UI (features)**: Compose screens + `@HiltViewModel`s exposing one immutable `StateFlow<UiState>` collected with
  `collectAsStateWithLifecycle`. No business logic in composables.
- **Domain** (`core:domain`, `core:model`): framework-free Kotlin. Repository interfaces and the two use cases that
  genuinely combine sources (`GetHomeFeedUseCase`, `ValidateCredentialsUseCase`).
- **Data** (`core:data` + sources): offline-first; Room is the source of truth, the network refreshes it.
- **Playback platform** (`core:playback:*`, `core:downloads`, `core:analytics`): owns everything Media3.

## Key runtime flows
- **Auth gate**: `AppViewModel` combines `AuthState` + active profile → `AppGate` → the shell replaces the back stack
  root (Login / ProfilePicker / Home). Features never navigate on auth themselves.
- **Playback**: `PlayerViewModel` → `PlaybackEngine` (`MediaControllerPlaybackEngine`) → `MediaController` →
  `PlaybackService`'s `MediaSession` → `PreloadAwarePlayer` → `ExoPlayer`. Session-side policy lives in
  `PlaybackCoordinator`. See `PLAYBACK_ENGINE.md`.
- **Offline**: `DownloadRepositoryImpl` coordinates Media3's `DownloadManager` (bytes/state) with Room (business
  metadata). See `PLAYBACK_ENGINE.md#downloads`.

## Boundary enforcement
`./gradlew verifyModuleGraph` (root `build.gradle.kts`) fails the build on: feature→feature edges, core→feature
edges, features using implementation modules (`core:data`, `core:network`, `core:database`, `core:datastore`,
`core:security`, `core:mockbackend`, `core:playback:media3`, `core:downloads`), the mock backend outside `mock*`
configurations, `core:testing` outside tests, and `core:model`/`core:domain` depending on anything but each other
and `core:common`. Current result: **143 edges, 0 violations**.

## Scaling the architecture (millions of users / many teams)
- Server-driven home rails (already data-driven by `RailDto`), CDN signed URLs (recovery already refreshes URLs on
  403/410), QoE aggregation server-side (outbox already batches), feature flags for rollouts.
- Team split along module seams: Discovery (`home`, `search`, `details`), Playback Platform (`playback:*`,
  `downloads`, `analytics`), Identity (`auth`, `profiles`, `security`), Client Platform (`designsystem`, `ui`,
  `navigation`, `build-logic`). The API module (`core:playback:api`) is the contract between Playback and feature teams.
