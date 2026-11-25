package dev.streamforge.core.mockbackend

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class MockProfile(val id: String, val accountId: String, val name: String, val avatarSeed: Int, val isKids: Boolean, val maxRank: Int)

@Serializable
internal data class MockProgress(val titleId: String, val positionMs: Long, val durationMs: Long, val completed: Boolean, val updatedAt: Long)

@Serializable
internal data class MockServerState(
    val profiles: List<MockProfile> = emptyList(),
    val watchlist: Map<String, List<String>> = emptyMap(),
    val progress: Map<String, Map<String, MockProgress>> = emptyMap(),
    val refreshTokens: Map<String, String> = emptyMap(),
    val nextProfileSeq: Int = 1,
)

/**
 * "Server-side" state for the in-process backend, persisted to a private file so the mock behaves
 * like a real server across app restarts (watchlist and profiles survive a reinstall of the client
 * cache). Access tokens are memory-only, like a real token service with short-lived tokens.
 */
internal class MockStateStore(private val file: File?, private val json: Json) {
    @Volatile var state: MockServerState = load()
        private set

    @Synchronized
    fun update(transform: (MockServerState) -> MockServerState): MockServerState {
        state = transform(state)
        file?.let { runCatching { it.writeText(json.encodeToString(MockServerState.serializer(), state)) } }
        return state
    }

    private fun load(): MockServerState =
        file?.takeIf { it.exists() }?.let { runCatching { json.decodeFromString(MockServerState.serializer(), it.readText()) }.getOrNull() }
            ?: MockServerState()
}
