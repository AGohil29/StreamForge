package dev.streamforge.core.mockbackend

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.common.Clock
import dev.streamforge.core.domain.repository.BackendFaultConfig
import dev.streamforge.core.network.dto.HomeDto
import dev.streamforge.core.network.dto.PageDto
import dev.streamforge.core.network.dto.PlaybackDto
import dev.streamforge.core.network.dto.ProfileDto
import dev.streamforge.core.network.dto.TitleSummaryDto
import dev.streamforge.core.network.dto.TokenResponseDto
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Test

class MockBackendTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private var now = 1_000_000L
    private val clock = object : Clock {
        override fun nowEpochMs() = now
        override fun elapsedRealtimeMs() = now
    }
    private var faults = BackendFaultConfig(accessTokenTtlSeconds = 60)
    private val backend = MockBackend(MockStateStore(null, json), json, clock) { faults }

    private fun login(): TokenResponseDto {
        val r = backend.handle("POST", "/v1/auth/login", emptyMap(), """{"email":"demo@streamforge.dev","password":"streamforge-demo"}""", null)
        assertThat(r.code).isEqualTo(200)
        return json.decodeFromString(TokenResponseDto.serializer(), r.body)
    }

    @Test fun `wrong password is rejected with a structured error`() {
        val r = backend.handle("POST", "/v1/auth/login", emptyMap(), """{"email":"demo@streamforge.dev","password":"nope-nope"}""", null)
        assertThat(r.code).isEqualTo(401)
        assertThat(r.body).contains("INVALID_CREDENTIALS")
    }

    @Test fun `access token expires after its ttl and refresh tokens rotate`() {
        val tokens = login()
        val auth = "Bearer ${tokens.accessToken}"
        assertThat(backend.handle("GET", "/v1/profiles", emptyMap(), null, auth).code).isEqualTo(200)
        now += 61_000
        assertThat(backend.handle("GET", "/v1/profiles", emptyMap(), null, auth).code).isEqualTo(401)

        val refreshBody = """{"refresh_token":"${tokens.refreshToken}"}"""
        assertThat(backend.handle("POST", "/v1/auth/refresh", emptyMap(), refreshBody, null).code).isEqualTo(200)
        // Reusing a rotated refresh token must fail.
        assertThat(backend.handle("POST", "/v1/auth/refresh", emptyMap(), refreshBody, null).code).isEqualTo(401)
    }

    @Test fun `kids profile is filtered server side for home, search and playback`() {
        val auth = "Bearer ${login().accessToken}"
        val profiles = json.decodeFromString(ListSerializer(ProfileDto.serializer()), backend.handle("GET", "/v1/profiles", emptyMap(), null, auth).body)
        val kids = profiles.single { it.isKids }

        val home = json.decodeFromString(HomeDto.serializer(), backend.handle("GET", "/v1/home", mapOf("profile_id" to kids.id, "max_rank" to "4"), null, auth).body)
        assertThat(home.rails.flatMap { it.items }.all { it.maturityRank <= 1 }).isTrue()
        assertThat(home.featured?.id).isEqualTo("big-buck-bunny")

        val search = json.decodeFromString(
            PageDto.serializer(TitleSummaryDto.serializer()),
            backend.handle("GET", "/v1/search", mapOf("q" to "", "max_rank" to "1", "limit" to "50"), null, auth).body,
        )
        assertThat(search.items.map { it.maturityRank }.maxOrNull()).isAtMost(1)

        val restricted = backend.handle("GET", "/v1/playback/ninefold", mapOf("profile_id" to kids.id), null, auth)
        assertThat(restricted.code).isEqualTo(403)
        assertThat(restricted.body).contains("MATURITY_RESTRICTED")
    }

    @Test fun `episode playback links to the next episode and carries markers`() {
        val auth = "Bearer ${login().accessToken}"
        val adult = json.decodeFromString(ListSerializer(ProfileDto.serializer()), backend.handle("GET", "/v1/profiles", emptyMap(), null, auth).body).first { !it.isKids }
        val r = backend.handle("GET", "/v1/playback/ember-station-s1e1", mapOf("profile_id" to adult.id), null, auth)
        val dto = json.decodeFromString(PlaybackDto.serializer(), r.body)
        assertThat(dto.nextContentId).isEqualTo("ember-station-s1e2")
        assertThat(dto.markers.introEndMs).isNotNull()
        assertThat(dto.isDemoStream).isTrue()
    }

    @Test fun `search paginates with a cursor`() {
        val auth = "Bearer ${login().accessToken}"
        val p1 = json.decodeFromString(PageDto.serializer(TitleSummaryDto.serializer()), backend.handle("GET", "/v1/search", mapOf("q" to "", "limit" to "10"), null, auth).body)
        assertThat(p1.items).hasSize(10)
        val p2 = json.decodeFromString(PageDto.serializer(TitleSummaryDto.serializer()), backend.handle("GET", "/v1/search", mapOf("q" to "", "limit" to "10", "cursor" to p1.nextCursor!!), null, auth).body)
        assertThat(p2.items.map { it.id }).containsNoneIn(p1.items.map { it.id })
    }

    @Test fun `profile limit is enforced`() {
        val auth = "Bearer ${login().accessToken}"
        repeat(3) { backend.handle("POST", "/v1/profiles", emptyMap(), """{"name":"P$it","is_kids":false}""", auth) }
        val sixth = backend.handle("POST", "/v1/profiles", emptyMap(), """{"name":"Extra","is_kids":false}""", auth)
        assertThat(sixth.code).isEqualTo(422)
        assertThat(sixth.body).contains("PROFILE_LIMIT")
    }
}
