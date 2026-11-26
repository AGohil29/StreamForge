# StreamForge — Product requirements

**Vision.** A premium VOD streaming app (movies and series) for Android phones, tablets and foldables, built on a
production-grade playback platform and a mock backend with real API contracts. Purpose: a Senior/Staff Android
portfolio focused on playback and media-platform engineering.

**Users.** Viewers (browse, watch, download, manage profiles); the engineer (inject faults, inspect QoE, explain internals).

**Out of scope.** Android TV, Cast, ads, live/EPG, payments, a production backend, Play Integrity, Firebase, profile PINs.

## Functional requirements (P0 must · P1 should)
| ID | Requirement | P |
|---|---|---|
| AUTH-1..5 | Email/password + demo login, validation; encrypted persistent session; single-flight refresh + proactive refresh; expiry → login; logout clears user data, keeps downloads | P0 |
| PROF-1..3 | ≤ 5 profiles; picker; kids profile filtered in repository + server; per-profile playback preferences | P0/P1 |
| HOME-1..2 | Hero, continue watching, trending, series, recommended, genre rows; SWR, offline cache, skeleton/empty/error | P0 |
| SRCH-1 | Debounced paginated search with type/genre filters and recent queries | P0 |
| DET-1..3 | Movie/series details, seasons/episodes with progress, watchlist, related, play/resume, download | P0 |
| PLAY-1..11 | HLS/DASH ABR; manual quality/audio/subtitles/speed; seek/gestures; buffering/error/retry/recovery; resume; PiP; MediaSession; skip intro; next-episode countdown; preloading; stats for nerds; network change policy | P0/P1 |
| DRM-1..4 | Widevine online (UAT); ClearKey; offline-licence investigation; FLAG_SECURE | P0/P1 |
| DL-1..6 | Start/progress/pause/resume/cancel/retry/delete; quality + Wi-Fi-only; process death/reboot/Android 15 timeout; expiry; storage; offline playback only in-app | P0/P1 |
| MY-1 | Watchlist, history, continue watching per profile with background sync | P0 |
| QOE-1..2 | QoE events, metrics, dev dashboard, JSON export | P0 |
| DEV-1 | Dev tools: backend/media fault injection, token TTL, DRM info | P0 |

## Non-functional targets (engineering goals, not guarantees)
| ID | Target | Status |
|---|---|---|
| PERF-1 | Cold start TTID < 600 ms on the physical device (release + Baseline Profile, median ≥ 10 runs) | **Met** on moto g37 power: 472.8 ms median |
| PERF-2 | Home scroll P90 frame < 16 ms, < 1% janky | **Met** on moto g37 power: P90 8.2 ms CPU, overrun only at P99 (+0.2 ms) |
| PERF-3 | TTFF median < 800 ms preloaded / < 2 s cold on Wi-Fi | Single device sample 475 ms (preloaded); no p50/p90 yet |
| PERF-4 | No leaked ExoPlayer/Surface/Activity after 20 cycles (LeakCanary) | Not yet run as a 20-cycle protocol |
| REL-1 | No crash under fault injection | Partially exercised (network loss) |
| A11Y-1 | TalkBack labels, 48 dp targets, 200% font scale, system captions | Labels/targets implemented; font-scale not audited |
| HONEST-1 | Every number states device and conditions | Applied throughout docs |

Acceptance criteria per milestone and the full specification are in the approved Phase 1 spec (conversation record);
the implemented state of every item is tracked in `IMPLEMENTATION_STATUS.md`.
