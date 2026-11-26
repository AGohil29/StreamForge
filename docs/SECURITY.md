# Security and privacy

| Control | Implementation | Verified by |
|---|---|---|
| Token storage | Tink AES-256-GCM AEAD; keyset wrapped by a non-exportable Android Keystore key; ciphertext in DataStore; associated data binds the record type (`EncryptedTokenStore`) | Code review; runtime login/restore on emulator |
| Backup | `allowBackup=false`, data-extraction rules exclude everything; a restored ciphertext could not be decrypted anyway (device-bound key) | Manifest |
| Decrypt failure | Treated as signed-out, never a crash | Code |
| Token refresh | Single-flight (`TokenRefresher` monitor lock), proactive 30 s window, reactive on 401 inside `AuthInterceptor` (D14); refresh 4xx → session cleared + `SessionExpired` | `TokenRefreshConcurrencyTest` (20 concurrent 401s → 1 refresh), `InterceptorBackendRefreshTest` |
| Bearer scope | Authorization header only on API calls; never on CDN/licence/image requests (separate OkHttp clients) | `NetworkModule` |
| Transport | Cleartext disabled (`network_security_config.xml`); user CAs trusted only in debug | Manifest/config |
| Certificate pinning | `remote` flavour: OkHttp `CertificatePinner` for the API host from build-time pins (primary + backup). Not applied to media CDNs or licence servers (third-party rotation). | `CertificatePinningTest` (match, rotation fails closed, backup pin) |
| Logging | Every Timber line passes `LogRedaction` (bearer, JWT, emails, token params, JSON secrets). Release: WARN+ only. OkHttp logging is debug-only with `Authorization` redacted | `LogRedactionTest` |
| R8 | Release: minify + shrink resources; keep rules for kotlinx.serialization and Retrofit interfaces | `assembleRemoteRelease` / `assembleMockRelease` build |
| Input validation | Login validation (`ValidateCredentialsUseCase`), profile name limits, search length cap | Unit tests |
| Downloads | App-private `noBackupFilesDir`, not exported; Widevine content stays encrypted at rest | Code |
| Screen capture | `FLAG_SECURE` during DRM playback | Emulator (black screenshots during ClearKey) |
| Mock code | `core:mockbackend` only on `mock*` configurations; CI checks the `remote` APK contains no mock classes | `verifyModuleGraph`, CI step |
| Secrets | None committed; demo credentials are mock-only; CI runs gitleaks | CI |

## What a client cannot protect
Clear (non-DRM) downloads on a rooted device; memory inspection; a repackaged APK; screen recording via external
cameras. Real protection needs DRM with hardware-backed secure decode (Widevine L1 — verified on the moto g37 power; the emulator is L3), short-lived
signed URLs and server-side entitlement checks. Play Integrity / root detection are out of scope (they require Play
Console and server-side verdict verification to be meaningful).

## Kids profile
Enforced server-side, in DAO queries and in the home use case. Known gap: no profile PIN, so a child can switch profiles.
