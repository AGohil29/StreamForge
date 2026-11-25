# Mock backend

`core:mockbackend` is only on the `mock` flavour's classpath. It is an OkHttp **application interceptor** added last
to the API and image clients, so every request still goes through Retrofit, kotlinx.serialization, `AuthInterceptor`,
`TokenRefresher` and `apiCall` error mapping. Requests to any other host pass through untouched.

| File | Role |
|---|---|
| `MockBackendInterceptor.kt` | Host routing (`api.streamforge.mock`, `cdn.streamforge.mock`), fault injection, HTTP adaptation |
| `MockBackend.kt` | Pure router (no Android/OkHttp types): auth, profiles, catalogue, search, playback, downloads, progress, watchlist |
| `MockStateStore` (`MockState.kt`) | "Server" state persisted to `noBackupFilesDir/mock_backend_state.json` |
| `MockCatalog.kt` / `MockStreams.kt` | Deterministic catalogue; stream mapping with licences and markers |
| `ArtworkRenderer.kt` | Procedural JPEG key art for the mock CDN |
| `MockBackendModule.kt` | Hilt bindings: backend interceptor, `DevControls`, demo credentials |

## Contract
| Endpoint | Notes |
|---|---|
| `POST /v1/auth/login` | demo: `demo@streamforge.dev` / `streamforge-demo` (mock-only credentials) |
| `POST /v1/auth/refresh` | refresh tokens rotate (single use); access TTL configurable (dev tools) |
| `POST /v1/auth/logout` | |
| `GET/POST/PATCH/DELETE /v1/profiles` | max 5; last profile cannot be deleted; kids → max rank 1 |
| `GET /v1/home?profile_id&max_rank` | rows filtered by maturity **server-side** |
| `GET /v1/titles/{id}`, `/related` | 403 `MATURITY_RESTRICTED` above the profile's rank |
| `GET /v1/search?q&type&genre&cursor&limit&max_rank` | offset cursor pagination |
| `GET /v1/genres` | |
| `GET /v1/playback/{contentId}?profile_id` | stream, format, DRM (scheme, licence URL, ClearKey keys), markers, next episode, offline entitlement, label, demo flag |
| `POST /v1/downloads/{id}/authorize` | |
| `PUT /v1/progress/{profileId}/{contentId}` | last-write-wins on client timestamp |
| `PUT/DELETE /v1/watchlist/{profileId}/{titleId}` | |
| `POST /v1/analytics/batch` | accepted (202) |

Errors: `{"error":{"code","message","retryable","trace_id","retry_after"}}` → `DomainError` in `ApiCall.kt`.

## Fault injection (Dev tools → Simulated backend)
latency + jitter · error rate (503) · offline (IOException) · malformed JSON on GET · forced 401 storm (revokes
access tokens) · access-token TTL · "expire token now". Media faults (`FaultInjectingDataSource`) fail segment
requests. Sessions run with any fault active are flagged in QoE.

## Switching to a real backend
Build the `remote` flavour with `-PstreamforgeApiBaseUrl=https://…` (and optionally `-PstreamforgeApiPins=sha256/…,sha256/…`).
No code above the data layer changes. `remote` has no `DevControls` and no demo account.
