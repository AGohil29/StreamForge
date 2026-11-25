package dev.streamforge.core.network.auth

import dev.streamforge.core.common.Clock
import dev.streamforge.core.security.TokenStore
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

private const val PROACTIVE_REFRESH_WINDOW_MS = 30_000L

private fun HttpUrl.isUnauthenticatedEndpoint() = encodedPath.endsWith("/auth/login") || encodedPath.endsWith("/auth/refresh")

/**
 * Attaches the bearer token to API requests only (never to CDNs or license servers that don't
 * expect it), refreshing proactively when the token is within 30 s of expiry.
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
        return chain.proceed(request.withBearer(tokens.accessToken))
    }
}

/** Reactive path: a 401 triggers at most one refresh per stale token, then one retry. */
class TokenAuthenticator @Inject constructor(
    private val refresher: TokenRefresher,
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        if (request.url.isUnauthenticatedEndpoint()) return null
        if (response.priorCount() >= 2) return null // already retried; avoid loops
        val stale = request.header("Authorization")?.removePrefix("Bearer ")
        val fresh = refresher.refresh(stale) ?: return null
        return request.withBearer(fresh.accessToken)
    }

    private fun Response.priorCount(): Int {
        var n = 1
        var prior = priorResponse
        while (prior != null) {
            n++
            prior = prior.priorResponse
        }
        return n
    }
}

internal fun Request.withBearer(token: String): Request = newBuilder().header("Authorization", "Bearer $token").build()
