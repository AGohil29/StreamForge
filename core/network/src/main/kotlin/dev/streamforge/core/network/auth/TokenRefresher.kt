package dev.streamforge.core.network.auth

import dev.streamforge.core.common.Clock
import dev.streamforge.core.network.AuthApi
import dev.streamforge.core.network.dto.RefreshRequestDto
import dev.streamforge.core.security.SessionTokens
import dev.streamforge.core.security.TokenStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single-flight token refresh. OkHttp calls this from its worker threads (blocking context), so a
 * plain monitor lock is the right primitive here — a coroutine Mutex would need runBlocking anyway.
 *
 * Concurrency contract (tested in TokenRefresherTest with 20 concurrent 401s):
 *  1. Callers pass the access token their failed request used.
 *  2. Inside the lock, if the stored token already differs, another thread refreshed — reuse it.
 *  3. Otherwise exactly one refresh request is made.
 *  4. A 4xx from refresh means the refresh token is dead: clear the session and emit SessionExpired.
 *     IO failures are transient and never sign the user out.
 */
@Singleton
class TokenRefresher @Inject constructor(
    private val authApi: AuthApi,
    private val store: TokenStore,
    private val events: SessionEventBus,
    private val clock: Clock,
) {
    private val lock = Any()
    private val count = AtomicInteger(0)
    private val _refreshCount = MutableStateFlow(0)
    val refreshCount: StateFlow<Int> = _refreshCount

    fun refresh(staleAccessToken: String?): SessionTokens? = synchronized(lock) {
        val current = runBlocking { store.current() } ?: return null
        if (staleAccessToken != null && current.accessToken != staleAccessToken) return current

        val response = try {
            authApi.refresh(RefreshRequestDto(current.refreshToken)).execute()
        } catch (e: IOException) {
            Timber.w("Token refresh failed transiently: ${e.javaClass.simpleName}")
            return null
        }
        val body = response.body()
        if (response.isSuccessful && body != null) {
            val updated = current.copy(
                accessToken = body.accessToken,
                refreshToken = body.refreshToken,
                accessTokenExpiresAtEpochMs = clock.nowEpochMs() + body.expiresInSeconds * 1000,
            )
            runBlocking { store.save(updated) }
            _refreshCount.value = count.incrementAndGet()
            return updated
        }
        if (response.code() in 400..499) {
            Timber.i("Refresh token rejected (${response.code()}); ending session")
            runBlocking { store.clear() }
            events.emitExpired()
        }
        return null
    }

    fun forceExpireLocally() {
        runBlocking {
            store.current()?.let { store.save(it.copy(accessTokenExpiresAtEpochMs = 0, accessToken = it.accessToken + ".expired")) }
        }
    }
}
