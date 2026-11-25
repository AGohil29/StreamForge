package dev.streamforge.core.data.repository

import dev.streamforge.core.common.Clock
import dev.streamforge.core.data.sync.SyncScheduler
import dev.streamforge.core.data.toSummary
import dev.streamforge.core.database.dao.CatalogDao
import dev.streamforge.core.database.dao.ProgressDao
import dev.streamforge.core.database.dao.WatchlistDao
import dev.streamforge.core.database.entity.PlaybackProgressEntity
import dev.streamforge.core.database.entity.SyncState
import dev.streamforge.core.database.entity.WatchlistEntity
import dev.streamforge.core.datastore.UserPreferencesDataSource
import dev.streamforge.core.domain.repository.AppSettings
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.SettingsRepository
import dev.streamforge.core.domain.repository.WatchlistRepository
import dev.streamforge.core.model.ContinueWatchingItem
import dev.streamforge.core.model.DownloadQuality
import dev.streamforge.core.model.PlaybackProgress
import dev.streamforge.core.model.TitleSummary
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Optimistic watchlist: the local write is the UI's truth immediately; the sync worker pushes it.
 * A permanent server rejection (4xx) rolls the local change back (see UserDataSyncWorker).
 */
@Singleton
class WatchlistRepositoryImpl @Inject constructor(
    private val dao: WatchlistDao,
    private val clock: Clock,
    private val sync: SyncScheduler,
) : WatchlistRepository {
    override fun watchlist(profileId: String): Flow<List<TitleSummary>> = dao.observeWatchlist(profileId).map { l -> l.map { it.toSummary() } }

    override fun isInWatchlist(profileId: String, titleId: String): Flow<Boolean> = dao.observeContains(profileId, titleId)

    override suspend fun setInWatchlist(profileId: String, titleId: String, inWatchlist: Boolean) {
        val existing = dao.entry(profileId, titleId)
        val state = if (inWatchlist) SyncState.PENDING_UPSERT else SyncState.PENDING_DELETE
        dao.upsert(WatchlistEntity(profileId, titleId, existing?.addedAt ?: clock.nowEpochMs(), state))
        sync.syncUserDataNow()
    }
}

@Singleton
class PlaybackProgressRepositoryImpl @Inject constructor(
    private val dao: ProgressDao,
    private val catalogDao: CatalogDao,
    private val sync: SyncScheduler,
) : PlaybackProgressRepository {

    override fun continueWatching(profileId: String, maxMaturityRank: Int): Flow<List<ContinueWatchingItem>> =
        dao.observeContinueWatching(profileId, maxMaturityRank).map { rows ->
            rows.map { row ->
                ContinueWatchingItem(
                    contentId = row.progress.contentId,
                    title = row.title.toSummary(),
                    episodeLabel = row.progress.episodeLabel,
                    positionMs = row.progress.positionMs,
                    durationMs = row.progress.durationMs,
                )
            }
        }

    override fun progress(profileId: String, contentId: String): Flow<PlaybackProgress?> = dao.observe(profileId, contentId).map { it?.toModel() }

    override fun progressForTitle(profileId: String, titleId: String): Flow<List<PlaybackProgress>> =
        dao.observeForTitle(profileId, titleId).map { l -> l.map { it.toModel() } }

    override suspend fun saveProgress(profileId: String, progress: PlaybackProgress) {
        val episode = if (progress.contentId != progress.titleId) catalogDao.episode(progress.contentId) else null
        dao.upsert(
            PlaybackProgressEntity(
                profileId = profileId,
                contentId = progress.contentId,
                titleId = progress.titleId,
                episodeLabel = episode?.let { "S${it.seasonNumber}:E${it.number} · ${it.name}" },
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                completed = progress.completed,
                updatedAt = progress.updatedAtEpochMs,
                syncState = SyncState.PENDING_UPSERT,
            ),
        )
        sync.syncUserDataSoon()
    }

    override fun history(profileId: String): Flow<List<TitleSummary>> = dao.observeHistory(profileId).map { l -> l.map { it.toSummary() } }

    private fun PlaybackProgressEntity.toModel() = PlaybackProgress(contentId, titleId, positionMs, durationMs, completed, updatedAt)
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(private val prefs: UserPreferencesDataSource) : SettingsRepository {
    override val settings: Flow<AppSettings> = prefs.settings
    override suspend fun setDownloadOnWifiOnly(value: Boolean) {
        prefs.setWifiOnly(value)
    }
    override suspend fun setDefaultDownloadQuality(value: DownloadQuality) {
        prefs.setDownloadQuality(value)
    }
}

@Singleton
class SearchHistoryRepositoryImpl @Inject constructor(private val prefs: UserPreferencesDataSource) : dev.streamforge.core.domain.repository.SearchHistoryRepository {
    override val recent: Flow<List<String>> = prefs.recentSearches
    override suspend fun add(query: String) = prefs.addRecentSearch(query)
}
