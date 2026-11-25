package dev.streamforge.core.security

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
data class SessionTokens(
    val accessToken: String,
    val refreshToken: String,
    /** Wall-clock expiry of the access token (epoch ms), from the server's `expires_in`. */
    val accessTokenExpiresAtEpochMs: Long,
    val accountId: String,
    val email: String,
    val displayName: String,
) {
    /** Never let tokens reach logs via toString(). */
    override fun toString(): String = "SessionTokens(accountId=$accountId, expiresAt=$accessTokenExpiresAtEpochMs)"
}

/**
 * Persistent, encrypted-at-rest session storage. Reads are cached in memory after first load so
 * the OkHttp interceptor never blocks on disk for every request.
 */
interface TokenStore {
    val tokens: Flow<SessionTokens?>
    suspend fun current(): SessionTokens?
    suspend fun save(tokens: SessionTokens)
    suspend fun clear()
}
