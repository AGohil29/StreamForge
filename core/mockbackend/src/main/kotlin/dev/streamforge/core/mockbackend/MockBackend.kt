package dev.streamforge.core.mockbackend

import dev.streamforge.core.common.Clock
import dev.streamforge.core.domain.repository.BackendFaultConfig
import dev.streamforge.core.network.dto.AccountDto
import dev.streamforge.core.network.dto.ApiErrorBodyDto
import dev.streamforge.core.network.dto.ApiErrorDto
import dev.streamforge.core.network.dto.CreateProfileDto
import dev.streamforge.core.network.dto.DownloadAuthorizationDto
import dev.streamforge.core.network.dto.EpisodeDto
import dev.streamforge.core.network.dto.GenreDto
import dev.streamforge.core.network.dto.HomeDto
import dev.streamforge.core.network.dto.LoginRequestDto
import dev.streamforge.core.network.dto.OfflineDto
import dev.streamforge.core.network.dto.PageDto
import dev.streamforge.core.network.dto.PlaybackDto
import dev.streamforge.core.network.dto.ProfileDto
import dev.streamforge.core.network.dto.ProgressDto
import dev.streamforge.core.network.dto.RailDto
import dev.streamforge.core.network.dto.RefreshRequestDto
import dev.streamforge.core.network.dto.SeasonDto
import dev.streamforge.core.network.dto.TitleDetailsDto
import dev.streamforge.core.network.dto.TitleSummaryDto
import dev.streamforge.core.network.dto.TokenResponseDto
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal data class MockResult(val code: Int, val body: String, val contentType: String = "application/json")

/**
 * Pure request router for the mock API. No Android or OkHttp types, so it is unit-testable and the
 * interceptor stays a thin adapter. Behaviour intentionally mirrors a real backend: auth,
 * per-profile maturity filtering on the server side, cursor pagination and structured errors.
 */
internal class MockBackend(
    private val store: MockStateStore,
    private val json: Json,
    private val clock: Clock,
    private val faults: () -> BackendFaultConfig,
) {
    private data class AccessGrant(val accountId: String, val expiresAt: Long)

    private val accessTokens = ConcurrentHashMap<String, AccessGrant>()

    private val accounts = mapOf(
        DEMO_EMAIL to Triple("acct-demo", DEMO_PASSWORD, "Demo Viewer"),
        "viewer@streamforge.dev" to Triple("acct-viewer", "streamforge-viewer", "Second Viewer"),
    )

    fun invalidateAccessTokens() = accessTokens.clear()

    fun handle(method: String, path: String, query: Map<String, String>, body: String?, authorization: String?): MockResult {
        val segments = path.trim('/').split('/').drop(1) // drop "v1"
        return try {
            when {
                method == "POST" && segments == listOf("auth", "login") -> login(decode(LoginRequestDto.serializer(), body))
                method == "POST" && segments == listOf("auth", "refresh") -> refresh(decode(RefreshRequestDto.serializer(), body))
                else -> {
                    val accountId = authenticate(authorization) ?: return error(401, "TOKEN_INVALID", "Access token missing, invalid or expired")
                    routeAuthed(method, segments, query, body, accountId)
                }
            }
        } catch (e: BadRequest) {
            error(400, "BAD_REQUEST", e.message ?: "Malformed request")
        }
    }

    private fun routeAuthed(method: String, s: List<String>, q: Map<String, String>, body: String?, accountId: String): MockResult = when {
        method == "POST" && s == listOf("auth", "logout") -> MockResult(204, "")
        method == "GET" && s == listOf("profiles") -> ok(ListSerializer(ProfileDto.serializer()), profilesFor(accountId).map { it.toDto() })
        method == "POST" && s == listOf("profiles") -> createProfile(accountId, decode(CreateProfileDto.serializer(), body))
        method == "PATCH" && s.size == 2 && s[0] == "profiles" -> updateProfile(accountId, s[1], decode(ProfileDto.serializer(), body))
        method == "DELETE" && s.size == 2 && s[0] == "profiles" -> deleteProfile(accountId, s[1])
        method == "GET" && s == listOf("home") -> home(accountId, q.getValue("profile_id"), q["max_rank"]?.toIntOrNull() ?: 4)
        method == "GET" && s == listOf("genres") -> ok(ListSerializer(GenreDto.serializer()), MockCatalog.genres.map { GenreDto(it.key, it.value) })
        method == "GET" && s == listOf("search") -> search(q)
        method == "GET" && s.size == 2 && s[0] == "titles" -> titleDetails(s[1], q["max_rank"]?.toIntOrNull() ?: 4)
        method == "GET" && s.size == 3 && s[0] == "titles" && s[2] == "related" -> related(s[1], q["max_rank"]?.toIntOrNull() ?: 4)
        method == "GET" && s.size == 2 && s[0] == "playback" -> playback(accountId, s[1], q.getValue("profile_id"))
        method == "POST" && s.size == 3 && s[0] == "downloads" && s[2] == "authorize" -> authorizeDownload(accountId, s[1], q.getValue("profile_id"))
        method == "PUT" && s.size == 3 && s[0] == "progress" -> putProgress(accountId, s[1], s[2], decode(ProgressDto.serializer(), body))
        method == "PUT" && s.size == 3 && s[0] == "watchlist" -> setWatchlist(accountId, s[1], s[2], add = true)
        method == "DELETE" && s.size == 3 && s[0] == "watchlist" -> setWatchlist(accountId, s[1], s[2], add = false)
        method == "POST" && s == listOf("analytics", "batch") -> MockResult(202, "")
        else -> error(404, "NOT_FOUND", "No route for $method /v1/${s.joinToString("/")}")
    }

    // ---------------- auth ----------------
    private fun login(req: LoginRequestDto): MockResult {
        val account = accounts[req.email.trim().lowercase()]
        if (account == null || account.second != req.password) return error(401, "INVALID_CREDENTIALS", "Email or password is incorrect")
        ensureDefaultProfiles(account.first, account.third)
        return issueTokens(account.first, req.email.trim().lowercase(), account.third)
    }

    private fun refresh(req: RefreshRequestDto): MockResult {
        val accountId = store.state.refreshTokens[req.refreshToken] ?: return error(401, "REFRESH_INVALID", "Refresh token revoked or unknown")
        // Rotation: the presented refresh token is single-use.
        store.update { it.copy(refreshTokens = it.refreshTokens - req.refreshToken) }
        val (email, info) = accounts.entries.first { it.value.first == accountId }.let { it.key to it.value }
        return issueTokens(accountId, email, info.third)
    }

    private fun issueTokens(accountId: String, email: String, name: String): MockResult {
        val ttl = faults().accessTokenTtlSeconds
        val access = "sf_at_" + UUID.randomUUID().toString().replace("-", "")
        val refresh = "sf_rt_" + UUID.randomUUID().toString().replace("-", "")
        accessTokens[access] = AccessGrant(accountId, clock.nowEpochMs() + ttl * 1000)
        store.update { it.copy(refreshTokens = it.refreshTokens + (refresh to accountId)) }
        return ok(TokenResponseDto.serializer(), TokenResponseDto(access, refresh, ttl, AccountDto(accountId, email, name)))
    }

    private fun authenticate(header: String?): String? {
        val token = header?.removePrefix("Bearer ")?.trim() ?: return null
        val grant = accessTokens[token] ?: return null
        if (grant.expiresAt <= clock.nowEpochMs()) {
            accessTokens.remove(token)
            return null
        }
        return grant.accountId
    }

    // ---------------- profiles ----------------
    private fun profilesFor(accountId: String) = store.state.profiles.filter { it.accountId == accountId }

    private fun ensureDefaultProfiles(accountId: String, name: String) {
        if (profilesFor(accountId).isNotEmpty()) return
        store.update { st ->
            val first = MockProfile("p-${st.nextProfileSeq}", accountId, name.substringBefore(' '), 3, isKids = false, maxRank = 4)
            val kids = MockProfile("p-${st.nextProfileSeq + 1}", accountId, "Kids", 11, isKids = true, maxRank = 1)
            st.copy(profiles = st.profiles + first + kids, nextProfileSeq = st.nextProfileSeq + 2)
        }
    }

    private fun createProfile(accountId: String, req: CreateProfileDto): MockResult {
        val name = req.name.trim()
        if (name.isEmpty() || name.length > 20) return error(422, "name", "Profile names must be 1–20 characters")
        if (profilesFor(accountId).size >= 5) return error(422, "PROFILE_LIMIT", "You can have up to 5 profiles")
        var created: MockProfile? = null
        store.update { st ->
            val p = MockProfile("p-${st.nextProfileSeq}", accountId, name, (st.nextProfileSeq * 7) % 12, req.isKids, if (req.isKids) 1 else 4)
            created = p
            st.copy(profiles = st.profiles + p, nextProfileSeq = st.nextProfileSeq + 1)
        }
        return ok(ProfileDto.serializer(), created!!.toDto(), code = 201)
    }

    private fun updateProfile(accountId: String, id: String, req: ProfileDto): MockResult {
        val existing = profilesFor(accountId).firstOrNull { it.id == id } ?: return error(404, "NOT_FOUND", "Profile not found")
        val name = req.name.trim()
        if (name.isEmpty() || name.length > 20) return error(422, "name", "Profile names must be 1–20 characters")
        val updated = existing.copy(name = name, isKids = req.isKids, maxRank = if (req.isKids) 1 else req.maxMaturityRank.coerceIn(0, 4))
        store.update { st -> st.copy(profiles = st.profiles.map { if (it.id == id) updated else it }) }
        return ok(ProfileDto.serializer(), updated.toDto())
    }

    private fun deleteProfile(accountId: String, id: String): MockResult {
        val mine = profilesFor(accountId)
        if (mine.none { it.id == id }) return error(404, "NOT_FOUND", "Profile not found")
        if (mine.size == 1) return error(422, "LAST_PROFILE", "An account needs at least one profile")
        store.update { st -> st.copy(profiles = st.profiles.filterNot { it.id == id }, watchlist = st.watchlist - id, progress = st.progress - id) }
        return MockResult(204, "")
    }

    private fun MockProfile.toDto() = ProfileDto(id, name, avatarSeed, isKids, maxRank)

    private fun profileOr403(accountId: String, profileId: String): MockProfile? = profilesFor(accountId).firstOrNull { it.id == profileId }

    // ---------------- catalogue ----------------
    private fun summary(t: MockTitle) = TitleSummaryDto(
        id = t.id, type = t.type, name = t.name, year = t.year,
        maturityLabel = MockCatalog.maturityLabel(t.rank), maturityRank = t.rank,
        posterUrl = "$CDN/art/poster/${t.id}.jpg", backdropUrl = "$CDN/art/backdrop/${t.id}.jpg",
        genreIds = t.genres, runtimeMinutes = t.runtime,
    )

    private fun visible(maxRank: Int) = MockCatalog.titles.filter { it.rank <= maxRank }

    private fun home(accountId: String, profileId: String, maxRank: Int): MockResult {
        val profile = profileOr403(accountId, profileId) ?: return error(403, "PROFILE_FORBIDDEN", "Profile does not belong to this account")
        val rank = minOf(maxRank, profile.maxRank)
        val pool = visible(rank).filterNot { "lab" in it.genres }
        val rng = Random(profileId.hashCode().toLong() xor faults().seed)
        val featured = if (profile.isKids) MockCatalog.byId.getValue("big-buck-bunny") else MockCatalog.byId.getValue("sintel")
        val rails = buildList {
            add(RailDto("trending", "Trending Now", "TRENDING", pool.sortedByDescending { (it.year * 31 + it.name.length) % 97 }.take(12).map(::summary)))
            add(RailDto("series", "Popular Series", "POPULAR_SERIES", pool.filter { it.type == "SERIES" }.map(::summary)))
            add(RailDto("recommended", "Recommended for ${profile.name}", "RECOMMENDED", pool.shuffled(rng).take(12).map(::summary)))
            add(RailDto("open-movies", "Open Movies · Blender Foundation", "GENRE", pool.filter { it.attribution != null && !it.isDemo }.map(::summary)))
            listOf("scifi", "thriller", "family", "documentary").forEach { g ->
                add(RailDto("genre-$g", MockCatalog.genres.getValue(g), "GENRE", pool.filter { g in it.genres }.map(::summary)))
            }
            if (!profile.isKids) add(RailDto("lab", "Playback Lab · DRM & formats", "GENRE", visible(rank).filter { "lab" in it.genres }.map(::summary)))
        }.filter { it.items.isNotEmpty() }
        return ok(HomeDto.serializer(), HomeDto(summary(featured).takeIf { featured.rank <= rank }, rails))
    }

    private fun titleDetails(id: String, maxRank: Int): MockResult {
        val t = MockCatalog.byId[id] ?: return error(404, "NOT_FOUND", "Title not found")
        if (t.rank > maxRank) return error(403, "MATURITY_RESTRICTED", "Not available on this profile")
        val seasons = MockCatalog.episodes(t).groupBy { it.season }.map { (s, eps) ->
            SeasonDto(s, "Season $s", eps.map { e -> EpisodeDto(e.id, e.number, e.name, e.synopsis, 1, "$CDN/art/still/${e.id}.jpg") })
        }
        return ok(TitleDetailsDto.serializer(), TitleDetailsDto(summary(t), t.synopsis, t.cast, seasons, t.attribution))
    }

    private fun related(id: String, maxRank: Int): MockResult {
        val t = MockCatalog.byId[id] ?: return error(404, "NOT_FOUND", "Title not found")
        val items = visible(maxRank).filter { it.id != id && it.genres.any { g -> g in t.genres } && "lab" !in it.genres }.take(10)
        return ok(ListSerializer(TitleSummaryDto.serializer()), items.map(::summary))
    }

    private fun search(q: Map<String, String>): MockResult {
        val text = q["q"].orEmpty().trim().lowercase()
        val maxRank = q["max_rank"]?.toIntOrNull() ?: 4
        val limit = (q["limit"]?.toIntOrNull() ?: 20).coerceIn(1, 50)
        val offset = q["cursor"]?.toIntOrNull() ?: 0
        val matches = visible(maxRank).filter { t ->
            (text.isEmpty() || t.name.lowercase().contains(text) || t.synopsis.lowercase().contains(text) || t.cast.any { it.lowercase().contains(text) }) &&
                (q["type"] == null || t.type == q["type"]) &&
                (q["genre"] == null || q["genre"] in t.genres)
        }.sortedWith(compareBy({ !it.name.lowercase().startsWith(text) }, { it.name }))
        val page = matches.drop(offset).take(limit)
        val next = (offset + limit).takeIf { it < matches.size }?.toString()
        return ok(PageDto.serializer(TitleSummaryDto.serializer()), PageDto(page.map(::summary), next))
    }

    // ---------------- playback / entitlement ----------------
    private fun resolveContent(contentId: String): Triple<MockTitle, MockCatalog.MockEpisode?, MockStream>? {
        MockCatalog.byId[contentId]?.let { return Triple(it, null, it.stream) }
        val ep = MockCatalog.episodeById(contentId) ?: return null
        val t = MockCatalog.byId.getValue(ep.titleId)
        // Alternate DASH/HLS across episodes so both pipelines get exercised in a binge session.
        val stream = if (ep.number % 2 == 0) MockStream.ANGEL_ONE_HLS else MockStream.ANGEL_ONE_DASH
        return Triple(t, ep, stream)
    }

    private fun playback(accountId: String, contentId: String, profileId: String): MockResult {
        val profile = profileOr403(accountId, profileId) ?: return error(403, "PROFILE_FORBIDDEN", "Profile does not belong to this account")
        val (t, ep, stream) = resolveContent(contentId) ?: return error(404, "NOT_FOUND", "Content not found")
        if (t.rank > profile.maxRank) return error(403, "MATURITY_RESTRICTED", "Not available on this profile")
        val next = ep?.let { e ->
            val all = MockCatalog.episodes(t)
            all.getOrNull(all.indexOfFirst { it.id == e.id } + 1)?.id
        }
        val dto = PlaybackDto(
            contentId = contentId,
            titleId = t.id,
            title = t.name,
            subtitle = ep?.let { "S${it.season}:E${it.number} · ${it.name}" },
            artworkUrl = "$CDN/art/backdrop/${t.id}.jpg",
            streamUrl = stream.url,
            format = stream.format,
            drm = stream.drm,
            markers = stream.markers,
            nextContentId = next,
            offline = OfflineDto(allowed = stream.offlineAllowed),
            streamLabel = stream.label,
            isDemoStream = t.isDemo || ep != null,
        )
        return ok(PlaybackDto.serializer(), dto)
    }

    private fun authorizeDownload(accountId: String, contentId: String, profileId: String): MockResult {
        val profile = profileOr403(accountId, profileId) ?: return error(403, "PROFILE_FORBIDDEN", "Profile does not belong to this account")
        val (t, _, stream) = resolveContent(contentId) ?: return error(404, "NOT_FOUND", "Content not found")
        val allowed = stream.offlineAllowed && t.rank <= profile.maxRank
        return ok(DownloadAuthorizationDto.serializer(), DownloadAuthorizationDto(allowed, if (allowed) null else "This title is not available for download"))
    }

    private fun putProgress(accountId: String, profileId: String, contentId: String, req: ProgressDto): MockResult {
        profileOr403(accountId, profileId) ?: return error(403, "PROFILE_FORBIDDEN", "Profile does not belong to this account")
        store.update { st ->
            val forProfile = st.progress[profileId].orEmpty()
            val existing = forProfile[contentId]
            // Last-write-wins on client timestamp (documented trade-off in DATA_FLOW.md).
            if (existing != null && existing.updatedAt > req.updatedAtEpochMs) return@update st
            st.copy(progress = st.progress + (profileId to forProfile + (contentId to MockProgress(req.titleId, req.positionMs, req.durationMs, req.completed, req.updatedAtEpochMs))))
        }
        return MockResult(204, "")
    }

    private fun setWatchlist(accountId: String, profileId: String, titleId: String, add: Boolean): MockResult {
        profileOr403(accountId, profileId) ?: return error(403, "PROFILE_FORBIDDEN", "Profile does not belong to this account")
        if (MockCatalog.byId[titleId] == null) return error(404, "NOT_FOUND", "Title not found")
        store.update { st ->
            val list = st.watchlist[profileId].orEmpty()
            st.copy(watchlist = st.watchlist + (profileId to if (add) (list - titleId) + titleId else list - titleId))
        }
        return MockResult(204, "")
    }

    // ---------------- helpers ----------------
    private class BadRequest(message: String) : Exception(message)

    private fun <T> decode(serializer: KSerializer<T>, body: String?): T =
        try {
            json.decodeFromString(serializer, body ?: throw BadRequest("Missing body"))
        } catch (e: IllegalArgumentException) {
            throw BadRequest("Malformed JSON body")
        }

    private fun <T> ok(serializer: KSerializer<T>, value: T, code: Int = 200) = MockResult(code, json.encodeToString(serializer, value))

    fun error(code: Int, errorCode: String, message: String, retryable: Boolean = code >= 500) = MockResult(
        code,
        json.encodeToString(ApiErrorDto.serializer(), ApiErrorDto(ApiErrorBodyDto(errorCode, message, retryable, traceId = UUID.randomUUID().toString().take(8)))),
    )

    companion object {
        const val CDN = "https://cdn.streamforge.mock"
        const val API_HOST = "api.streamforge.mock"
        const val CDN_HOST = "cdn.streamforge.mock"

        /** Demo account of the mock backend only. Not a real credential; documented in README. */
        const val DEMO_EMAIL = "demo@streamforge.dev"
        const val DEMO_PASSWORD = "streamforge-demo"
    }
}
