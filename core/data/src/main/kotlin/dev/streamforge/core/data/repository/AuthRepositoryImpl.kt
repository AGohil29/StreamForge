package dev.streamforge.core.data.repository

import dev.streamforge.core.common.ApplicationScope
import dev.streamforge.core.common.Clock
import dev.streamforge.core.data.sync.SyncScheduler
import dev.streamforge.core.database.StreamForgeDatabase
import dev.streamforge.core.datastore.UserPreferencesDataSource
import dev.streamforge.core.domain.repository.AuthRepository
import dev.streamforge.core.domain.repository.DemoCredentials
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.SessionEvents
import dev.streamforge.core.model.Account
import dev.streamforge.core.model.AuthState
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.apiCall
import dev.streamforge.core.network.dto.LoginRequestDto
import dev.streamforge.core.network.dto.LogoutRequestDto
import dev.streamforge.core.security.SessionTokens
import dev.streamforge.core.security.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: StreamForgeApi,
    private val tokenStore: TokenStore,
    private val database: StreamForgeDatabase,
    private val prefs: UserPreferencesDataSource,
    private val profiles: ProfileRepository,
    private val demo: Optional<DemoCredentials>,
    private val clock: Clock,
    private val sync: SyncScheduler,
    sessionEvents: SessionEvents,
    @ApplicationScope private val scope: CoroutineScope,
) : AuthRepository {

    private val expired = MutableStateFlow(false)

    init {
        scope.launch {
            sessionEvents.sessionExpired.collect {
                clearLocalUserState()
                expired.value = true
            }
        }
    }

    override val authState: Flow<AuthState> = combine(tokenStore.tokens, expired) { tokens, isExpired ->
        when {
            tokens != null -> AuthState.SignedIn(Account(tokens.accountId, tokens.email, tokens.displayName))
            isExpired -> AuthState.SessionExpired
            else -> AuthState.SignedOut
        }
    }.distinctUntilChanged()

    override suspend fun login(email: String, password: String): DataResult<Unit> {
        val result = apiCall { api.login(LoginRequestDto(email.trim().lowercase(), password)) }
        return when (result) {
            is DataResult.Failure -> result

            is DataResult.Success -> {
                val dto = result.value
                tokenStore.save(
                    SessionTokens(
                        accessToken = dto.accessToken,
                        refreshToken = dto.refreshToken,
                        accessTokenExpiresAtEpochMs = clock.nowEpochMs() + dto.expiresInSeconds * 1000,
                        accountId = dto.account.id,
                        email = dto.account.email,
                        displayName = dto.account.displayName,
                    ),
                )
                expired.value = false
                profiles.refresh()
                sync.schedulePeriodic()
                DataResult.Success(Unit)
            }
        }
    }

    override suspend fun loginWithDemoAccount(): DataResult<Unit> {
        val creds = demo.orElse(null) ?: return DataResult.Failure(DomainError.Forbidden("DEMO_UNAVAILABLE"))
        return login(creds.email, creds.password)
    }

    override suspend fun logout() {
        tokenStore.current()?.let { t -> apiCall { api.logout(LogoutRequestDto(t.refreshToken)) } } // best effort
        clearLocalUserState()
    }

    override suspend fun acknowledgeSessionExpired() {
        expired.value = false
    }

    /** Downloads are intentionally kept (spec FR-AUTH-5); they are locked until the next sign-in. */
    private suspend fun clearLocalUserState() {
        sync.cancelAll()
        tokenStore.clear()
        prefs.clearUserScoped()
        database.clearUserData()
    }
}
