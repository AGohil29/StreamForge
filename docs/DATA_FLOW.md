# Data flow

## Read path (offline-first)
```
Composable ← StateFlow<UiState> ← ViewModel ← Flow (Room DAO) ← Room
                                       │
                                       └── refresh() → Retrofit → (mock interceptor | real API) → upsert Room
```
- Home: `CatalogRepositoryImpl.homeFeed()` combines `home_meta`, `rail`, `rail_item`+`title`. `refreshHome()` skips
  inside a 5-minute TTL (stale-while-revalidate); a failed refresh keeps cached rails and flags `isStale`.
  The swap is atomic (`CatalogDao.replaceHome` in one transaction).
- Kids filtering is applied three times on purpose: server (`max_rank`), DAO queries (`maturityRank <= :maxRank`) and
  `GetHomeFeedUseCase` — a cached adult row can never surface on a kids profile.
- Search: `Pager(RemoteMediator → Room)`; the UI pages from Room only (`CatalogDao.searchPagingSource`).
- Details: title + episodes + related cached; details TTL 30 minutes.

## Write path
- Watchlist: optimistic Room write with `PENDING_UPSERT/PENDING_DELETE` → `UserDataSyncWorker` → rollback on 4xx.
- Progress: written every 10 s while playing and on pause/stop/end (`PlaybackCoordinator.persistProgress`) →
  `PENDING_UPSERT` → coalesced sync after 15 s. Conflict policy: last-write-wins on client timestamp (documented
  trade-off; a production system would use server time or vector clocks for multi-device).
- Profile playback preferences are device-local in this version.

## Session
`EncryptedTokenStore` (Tink AEAD, Keystore-wrapped keyset) → `AuthRepository.authState` → `AppViewModel` gate.
On session expiry or logout: WorkManager jobs cancelled, tokens cleared, user tables cleared
(`StreamForgeDatabase.clearUserData`); catalogue cache and downloads are kept (downloads require sign-in to play
because playback resolution needs a profile).

## Analytics
`QoeCollector` → `QoeRepository.appendEvents` (batched every ~1 s tick) → `endSession` computes the summary →
`analytics_outbox` → `AnalyticsUploadWorker` (backoff) → `POST /v1/analytics/batch`. Only the last 200 sessions are kept.
