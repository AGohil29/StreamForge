package dev.streamforge.core.network.auth

import dev.streamforge.core.common.Clock
import dev.streamforge.core.security.TokenStore
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

private const val PROACTIVE_REFRESH_WINDOW_MS = 30_000L

private fun HttpUrl.isUnauthenticatedEndpoint() = encodedPath.endsWith("/auth/login") || encodedPath.endsWith("/auth/refresh")

/**
 * Attaches the bearer token to API requests only, refreshes proactively within 30 s of expiry, and
 * reactively on a 401: one single-flight refresh, then exactly one retry.
 *
 * Why an interceptor and not an OkHttp Authenticator: Authenticators only see responses from the
 * network layer. The mock backend (and any other application-level interceptor that answers
 * requests) sits above that layer, so a 401 from it would never reach an Authenticator. Doing it
 * here behaves identically against the in-process mock and a real server (found on-device, see
 * ENGINEERING_DECISIONS D14).
 */
class AuthInterceptor @Inject constructor(
    private val store: TokenStore,
    private val refresher: TokenRefresher,
    private val clock: Clock,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.isUnauthenticatedEndpoint()) return chain.proceed(request)
        var tokens = runBlocking { store.current() } ?: return chain.proceed(request)
        if (tokens.accessTokenExpiresAtEpochMs - clock.nowEpochMs() < PROACTIVE_REFRESH_WINDOW_MS) {
            tokens = refresher.refresh(tokens.accessToken) ?: tokens
        }
        val response = chain.proceed(request.withBearer(tokens.accessToken))
        if (response.code != 401) return response
        val fresh = refresher.refresh(tokens.accessToken) ?: return response
        response.close()
        return chain.proceed(request.withBearer(fresh.accessToken))
    }
}

internal fun Request.withBearer(token: String): Request = newBuilder().header("Authorization", "Bearer $token").build()
