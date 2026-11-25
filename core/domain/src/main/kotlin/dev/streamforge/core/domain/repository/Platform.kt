package dev.streamforge.core.domain.repository

import dev.streamforge.core.model.NetworkStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface NetworkMonitor {
    val status: StateFlow<NetworkStatus>
}

/** Emits when the session must end (refresh token rejected). Collected by the app shell. */
interface SessionEvents {
    val sessionExpired: Flow<Unit>
}

/**
 * Developer-only controls (debug builds). In the `remote` flavour these are no-ops.
 * Every simulated condition is labelled in QoE/provenance so it can never pass as a real measurement.
 */
data class BackendFaultConfig(
    val latencyMs: Long = 250,
    val latencyJitterMs: Long = 250,
    val errorRatePercent: Int = 0,
    val offline: Boolean = false,
    val forceUnauthorizedNext: Int = 0,
    val malformedJson: Boolean = false,
    val accessTokenTtlSeconds: Long = 900,
    val seed: Long = 42,
)

data class MediaFaultConfig(
    /** Fail media segment requests to simulate network loss mid-playback. */
    val failMediaRequests: Boolean = false,
    val mediaHttpErrorCode: Int? = null,
)

interface DevControls {
    val isAvailable: Boolean
    val backendFaults: StateFlow<BackendFaultConfig>
    val mediaFaults: StateFlow<MediaFaultConfig>
    fun updateBackend(transform: (BackendFaultConfig) -> BackendFaultConfig)
    fun updateMedia(transform: (MediaFaultConfig) -> MediaFaultConfig)

    /** Count of access-token refreshes performed, to demonstrate single-flight refresh. */
    val tokenRefreshCount: StateFlow<Int>
    fun expireAccessTokenNow()
}

/** Demo-account credentials for the "Use demo account" button; bound only where a demo exists (mock flavour). */
data class DemoCredentials(val email: String, val password: String)
