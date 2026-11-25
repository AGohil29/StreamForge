package dev.streamforge.core.domain.repository

import androidx.paging.PagingData
import dev.streamforge.core.model.AuthState
import dev.streamforge.core.model.ContinueWatchingItem
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DownloadItem
import dev.streamforge.core.model.DownloadQuality
import dev.streamforge.core.model.Genre
import dev.streamforge.core.model.HomeFeed
import dev.streamforge.core.model.PlaybackProgress
import dev.streamforge.core.model.PlaybackSpec
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.model.SearchQuery
import dev.streamforge.core.model.StorageInfo
import dev.streamforge.core.model.TitleDetails
import dev.streamforge.core.model.TitleSummary
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val authState: Flow<AuthState>
    suspend fun login(email: String, password: String): DataResult<Unit>
    suspend fun loginWithDemoAccount(): DataResult<Unit>
    suspend fun logout()

    /** Clears an expired-session marker after the UI has shown it. */
    suspend fun acknowledgeSessionExpired()
}

interface ProfileRepository {
    val profiles: Flow<List<Profile>>

    /** Active profile, or null when none is selected yet. Kids filtering derives from this. */
    val activeProfile: Flow<Profile?>
    suspend fun refresh(): DataResult<Unit>
    suspend fun select(profileId: String)
    suspend fun create(name: String, isKids: Boolean): DataResult<Profile>
    suspend fun update(profile: Profile): DataResult<Profile>
    suspend fun updatePreferences(profileId: String, preferences: ProfilePreferences)
    suspend fun delete(profileId: String): DataResult<Unit>
}

interface CatalogRepository {
    /** Cached home feed for the profile (offline-first). Emits stale data while refreshing. */
    fun homeFeed(profile: Profile): Flow<HomeFeed?>
    suspend fun refreshHome(profile: Profile, force: Boolean = false): DataResult<Unit>
    fun title(titleId: String, maxMaturityRank: Int): Flow<TitleDetails?>
    suspend fun refreshTitle(titleId: String, maxMaturityRank: Int): DataResult<Unit>
    fun related(titleId: String, maxMaturityRank: Int): Flow<List<TitleSummary>>
    fun search(query: SearchQuery, maxMaturityRank: Int): Flow<PagingData<TitleSummary>>
    fun genres(): Flow<List<Genre>>
    suspend fun refreshGenres(): DataResult<Unit>
}

interface WatchlistRepository {
    fun watchlist(profileId: String): Flow<List<TitleSummary>>
    fun isInWatchlist(profileId: String, titleId: String): Flow<Boolean>

    /** Optimistic: writes locally, syncs in the background, rolls back on permanent failure. */
    suspend fun setInWatchlist(profileId: String, titleId: String, inWatchlist: Boolean)
}

interface PlaybackProgressRepository {
    fun continueWatching(profileId: String, maxMaturityRank: Int): Flow<List<ContinueWatchingItem>>
    fun progress(profileId: String, contentId: String): Flow<PlaybackProgress?>
    fun progressForTitle(profileId: String, titleId: String): Flow<List<PlaybackProgress>>
    suspend fun saveProgress(profileId: String, progress: PlaybackProgress)
    fun history(profileId: String): Flow<List<TitleSummary>>
}

interface PlaybackRepository {
    /** Resolves a playable spec (stream, DRM, markers, entitlement) for a content id. */
    suspend fun resolve(contentId: String, profileId: String): DataResult<PlaybackSpec>
}

interface DownloadRepository {
    val downloads: Flow<List<DownloadItem>>
    fun download(contentId: String): Flow<DownloadItem?>
    suspend fun start(contentId: String, profileId: String, quality: DownloadQuality): DataResult<Unit>
    suspend fun pause(contentId: String)
    suspend fun resume(contentId: String)
    suspend fun retry(contentId: String)
    suspend fun remove(contentId: String)
    suspend fun storageInfo(): StorageInfo
}

data class AppSettings(
    val downloadOnWifiOnly: Boolean = true,
    val defaultDownloadQuality: DownloadQuality = DownloadQuality.STANDARD,
)

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setDownloadOnWifiOnly(value: Boolean)
    suspend fun setDefaultDownloadQuality(value: DownloadQuality)
}

interface SearchHistoryRepository {
    val recent: Flow<List<String>>
    suspend fun add(query: String)
}
