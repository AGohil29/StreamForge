package dev.streamforge.core.testing

import androidx.paging.PagingData
import dev.streamforge.core.domain.repository.AuthRepository
import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.WatchlistRepository
import dev.streamforge.core.model.Account
import dev.streamforge.core.model.AuthState
import dev.streamforge.core.model.ContinueWatchingItem
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.Genre
import dev.streamforge.core.model.HomeFeed
import dev.streamforge.core.model.PlaybackProgress
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.model.SearchQuery
import dev.streamforge.core.model.TitleDetails
import dev.streamforge.core.model.TitleSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class FakeAuthRepository : AuthRepository {
    val state = MutableStateFlow<AuthState>(AuthState.SignedOut)
    var nextLoginResult: DataResult<Unit> = DataResult.Success(Unit)
    val loginCalls = mutableListOf<Pair<String, String>>()

    override val authState: Flow<AuthState> = state
    override suspend fun login(email: String, password: String): DataResult<Unit> {
        loginCalls += email to password
        if (nextLoginResult is DataResult.Success) state.value = AuthState.SignedIn(Account("a", email, "Test"))
        return nextLoginResult
    }
    override suspend fun loginWithDemoAccount() = login("demo@test", "demo-password")
    override suspend fun logout() {
        state.value = AuthState.SignedOut
    }
    override suspend fun acknowledgeSessionExpired() {
        state.value = AuthState.SignedOut
    }
}

class FakeProfileRepository(initial: List<Profile> = listOf(TestData.adult, TestData.kids)) : ProfileRepository {
    val list = MutableStateFlow(initial)
    val active = MutableStateFlow<Profile?>(null)
    override val profiles: Flow<List<Profile>> = list
    override val activeProfile: Flow<Profile?> = active
    override suspend fun refresh(): DataResult<Unit> = DataResult.Success(Unit)
    override suspend fun select(profileId: String) {
        active.value = list.value.first { it.id == profileId }
    }
    override suspend fun create(name: String, isKids: Boolean): DataResult<Profile> {
        if (list.value.size >= Profile.MAX_PROFILES) return DataResult.Failure(DomainError.Validation("PROFILE_LIMIT", "limit"))
        val p = Profile("p-${list.value.size + 1}", name, 1, isKids, if (isKids) 1 else 4, ProfilePreferences())
        list.value = list.value + p
        return DataResult.Success(p)
    }
    override suspend fun update(profile: Profile): DataResult<Profile> {
        list.value = list.value.map { if (it.id == profile.id) profile else it }
        return DataResult.Success(profile)
    }
    override suspend fun updatePreferences(profileId: String, preferences: ProfilePreferences) {
        list.value = list.value.map { if (it.id == profileId) it.copy(preferences = preferences) else it }
        active.value = active.value?.let { if (it.id == profileId) it.copy(preferences = preferences) else it }
    }
    override suspend fun delete(profileId: String): DataResult<Unit> {
        list.value = list.value.filterNot { it.id == profileId }
        return DataResult.Success(Unit)
    }
}

class FakeCatalogRepository : CatalogRepository {
    val feeds = MutableStateFlow<Map<String, HomeFeed>>(emptyMap())
    val details = MutableStateFlow<Map<String, TitleDetails>>(emptyMap())
    var refreshResult: DataResult<Unit> = DataResult.Success(Unit)
    var refreshCount = 0

    override fun homeFeed(profile: Profile): Flow<HomeFeed?> = feeds.map { it[profile.id] }
    override suspend fun refreshHome(profile: Profile, force: Boolean): DataResult<Unit> {
        refreshCount++
        return refreshResult
    }
    override fun title(titleId: String, maxMaturityRank: Int): Flow<TitleDetails?> = details.map { it[titleId]?.takeIf { d -> d.summary.maturity.rank <= maxMaturityRank } }
    override suspend fun refreshTitle(titleId: String, maxMaturityRank: Int): DataResult<Unit> = refreshResult
    override fun related(titleId: String, maxMaturityRank: Int): Flow<List<TitleSummary>> = flowOf(emptyList())
    override fun search(query: SearchQuery, maxMaturityRank: Int): Flow<PagingData<TitleSummary>> = flowOf(PagingData.empty())
    override fun genres(): Flow<List<Genre>> = flowOf(listOf(Genre("drama", "Drama")))
    override suspend fun refreshGenres(): DataResult<Unit> = DataResult.Success(Unit)
}

class FakeWatchlistRepository : WatchlistRepository {
    val entries = MutableStateFlow<Set<Pair<String, String>>>(emptySet())
    override fun watchlist(profileId: String): Flow<List<TitleSummary>> = entries.map { s -> s.filter { it.first == profileId }.map { TestData.title(it.second) } }
    override fun isInWatchlist(profileId: String, titleId: String): Flow<Boolean> = entries.map { (profileId to titleId) in it }
    override suspend fun setInWatchlist(profileId: String, titleId: String, inWatchlist: Boolean) {
        entries.value = if (inWatchlist) entries.value + (profileId to titleId) else entries.value - (profileId to titleId)
    }
}

class FakeProgressRepository : PlaybackProgressRepository {
    val continueWatchingItems = MutableStateFlow<List<ContinueWatchingItem>>(emptyList())
    val saved = MutableStateFlow<Map<Pair<String, String>, PlaybackProgress>>(emptyMap())
    val historyItems = MutableStateFlow<List<TitleSummary>>(emptyList())
    override fun continueWatching(profileId: String, maxMaturityRank: Int) = continueWatchingItems.map { l -> l.filter { it.title.maturity.rank <= maxMaturityRank } }
    override fun progress(profileId: String, contentId: String) = saved.map { it[profileId to contentId] }
    override fun progressForTitle(profileId: String, titleId: String) = saved.map { m -> m.filterKeys { it.first == profileId }.values.filter { it.titleId == titleId } }
    override suspend fun saveProgress(profileId: String, progress: PlaybackProgress) {
        saved.value = saved.value + ((profileId to progress.contentId) to progress)
    }
    override fun history(profileId: String): Flow<List<TitleSummary>> = historyItems
}
