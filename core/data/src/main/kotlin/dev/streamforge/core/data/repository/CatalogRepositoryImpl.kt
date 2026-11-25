package dev.streamforge.core.data.repository

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.paging.map
import dev.streamforge.core.common.Clock
import dev.streamforge.core.data.toDetails
import dev.streamforge.core.data.toEntity
import dev.streamforge.core.data.toEpisodeEntities
import dev.streamforge.core.data.toSummary
import dev.streamforge.core.database.dao.CatalogDao
import dev.streamforge.core.database.entity.GenreEntity
import dev.streamforge.core.database.entity.HomeMetaEntity
import dev.streamforge.core.database.entity.RailEntity
import dev.streamforge.core.database.entity.RailItemEntity
import dev.streamforge.core.database.entity.RelatedEntity
import dev.streamforge.core.database.entity.SearchRemoteKeyEntity
import dev.streamforge.core.database.entity.SearchResultEntity
import dev.streamforge.core.database.entity.TitleEntity
import dev.streamforge.core.database.entity.TitleGenreEntity
import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.Genre
import dev.streamforge.core.model.HomeFeed
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.Rail
import dev.streamforge.core.model.RailType
import dev.streamforge.core.model.SearchQuery
import dev.streamforge.core.model.TitleDetails
import dev.streamforge.core.model.TitleSummary
import dev.streamforge.core.model.map
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.apiCall
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Offline-first catalogue (ADR-06). Room is the single source of truth; network refreshes write to
 * Room and the UI observes Room. Stale-while-revalidate: cached data is emitted immediately with an
 * `isStale` flag and refreshed in the background when older than its TTL.
 */
@Singleton
class CatalogRepositoryImpl @Inject constructor(
    private val api: StreamForgeApi,
    private val dao: CatalogDao,
    private val clock: Clock,
) : CatalogRepository {

    override fun homeFeed(profile: Profile): Flow<HomeFeed?> = combine(
        dao.observeHomeMeta(profile.id),
        dao.observeRails(profile.id),
        dao.observeRailItems(profile.id),
    ) { meta, rails, items ->
        if (meta == null) return@combine null
        val byRail = items.groupBy { it.railId }
        val featured = meta.featuredTitleId?.let { id -> items.firstOrNull { it.title.id == id }?.title ?: dao.title(id) }
        HomeFeed(
            featured = featured?.toSummary(),
            continueWatching = emptyList(),
            rails = rails.map { r ->
                Rail(r.id, r.label, runCatching { RailType.valueOf(r.type) }.getOrDefault(RailType.GENRE), byRail[r.id].orEmpty().map { it.title.toSummary() })
            },
            isStale = clock.nowEpochMs() - meta.fetchedAt > HOME_TTL_MS,
        )
    }

    override suspend fun refreshHome(profile: Profile, force: Boolean): DataResult<Unit> {
        val meta = dao.homeMeta(profile.id)
        if (!force && meta != null && clock.nowEpochMs() - meta.fetchedAt < HOME_TTL_MS) return DataResult.Success(Unit)
        return apiCall { api.home(profile.id, profile.maxMaturityRank) }.map { dto ->
            val now = clock.nowEpochMs()
            val all = (dto.rails.flatMap { it.items } + listOfNotNull(dto.featured)).distinctBy { it.id }
            dao.upsertSummaries(all.map { it.toEntity(now) })
            dao.upsertTitleGenres(all.flatMap { t -> t.genreIds.map { TitleGenreEntity(t.id, it) } })
            dao.replaceHome(
                profileId = profile.id,
                meta = HomeMetaEntity(profile.id, dto.featured?.id, now),
                rails = dto.rails.mapIndexed { i, r -> RailEntity(profile.id, r.id, r.label, r.type, i, now) },
                items = dto.rails.flatMap { r -> r.items.mapIndexed { i, t -> RailItemEntity(profile.id, r.id, i, t.id) } },
            )
        }
    }

    override fun title(titleId: String, maxMaturityRank: Int): Flow<TitleDetails?> = combine(
        dao.observeTitle(titleId, maxMaturityRank),
        dao.observeEpisodes(titleId),
        dao.observeGenres(),
    ) { title, episodes, genres ->
        title?.toDetails(episodes, genres.associate { it.id to it.name })
    }

    override suspend fun refreshTitle(titleId: String, maxMaturityRank: Int): DataResult<Unit> {
        val cached = dao.title(titleId)
        val fresh = cached?.detailsFetchedAt?.let { clock.nowEpochMs() - it < DETAILS_TTL_MS } ?: false
        if (fresh) return DataResult.Success(Unit)
        return apiCall { api.title(titleId, maxMaturityRank) }.map { dto ->
            val now = clock.nowEpochMs()
            dao.upsertTitlesRaw(listOf(dto.toEntity(now)))
            dao.replaceEpisodes(titleId, dto.toEpisodeEntities())
            val related = apiCall { api.related(titleId, maxMaturityRank) }
            if (related is DataResult.Success) {
                dao.upsertSummaries(related.value.map { it.toEntity(now) })
                dao.replaceRelated(titleId, related.value.mapIndexed { i, t -> RelatedEntity(titleId, i, t.id) })
            }
        }
    }

    override fun related(titleId: String, maxMaturityRank: Int): Flow<List<TitleSummary>> =
        dao.observeRelated(titleId, maxMaturityRank).map { list -> list.map { it.toSummary() } }

    @OptIn(ExperimentalPagingApi::class)
    override fun search(query: SearchQuery, maxMaturityRank: Int): Flow<PagingData<TitleSummary>> {
        val key = "${query.cacheKey}|r$maxMaturityRank"
        return Pager(
            config = PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PAGE_SIZE / 2, enablePlaceholders = false),
            remoteMediator = SearchRemoteMediator(api, dao, clock, query, key, maxMaturityRank),
            pagingSourceFactory = { dao.searchPagingSource(key, maxMaturityRank) },
        ).flow.map { data -> data.map { it.toSummary() } }
    }

    override fun genres(): Flow<List<Genre>> = dao.observeGenres().map { list -> list.map { Genre(it.id, it.name) } }

    override suspend fun refreshGenres(): DataResult<Unit> = apiCall { api.genres() }.map { list ->
        dao.upsertGenres(list.mapIndexed { i, g -> GenreEntity(g.id, g.name, i) })
    }

    companion object {
        const val HOME_TTL_MS = 5 * 60_000L
        const val DETAILS_TTL_MS = 30 * 60_000L
        const val PAGE_SIZE = 20
    }
}

/** Network → Room pagination for search. The UI pages from Room only, so results survive rotation and offline. */
@OptIn(ExperimentalPagingApi::class)
internal class SearchRemoteMediator(
    private val api: StreamForgeApi,
    private val dao: CatalogDao,
    private val clock: Clock,
    private val query: SearchQuery,
    private val key: String,
    private val maxRank: Int,
) : RemoteMediator<Int, TitleEntity>() {

    override suspend fun initialize(): InitializeAction {
        val remoteKey = dao.remoteKey(key)
        return if (remoteKey != null && clock.nowEpochMs() - remoteKey.fetchedAt < 10 * 60_000L) {
            InitializeAction.SKIP_INITIAL_REFRESH
        } else {
            InitializeAction.LAUNCH_INITIAL_REFRESH
        }
    }

    override suspend fun load(loadType: LoadType, state: PagingState<Int, TitleEntity>): MediatorResult {
        val cursor = when (loadType) {
            LoadType.REFRESH -> null
            LoadType.PREPEND -> return MediatorResult.Success(endOfPaginationReached = true)
            LoadType.APPEND -> {
                val remoteKey = dao.remoteKey(key) ?: return MediatorResult.Success(endOfPaginationReached = false)
                remoteKey.nextCursor ?: return MediatorResult.Success(endOfPaginationReached = true)
            }
        }
        return when (
            val r = apiCall {
                api.search(query.text.trim(), query.type?.name, query.genreId, cursor, state.config.pageSize, maxRank)
            }
        ) {
            is DataResult.Failure -> MediatorResult.Error(DomainErrorException(r.error))
            is DataResult.Success -> {
                val now = clock.nowEpochMs()
                if (loadType == LoadType.REFRESH) {
                    dao.clearSearch(key)
                    dao.clearRemoteKey(key)
                }
                val start = dao.maxSearchPosition(key) + 1
                dao.upsertSummaries(r.value.items.map { it.toEntity(now) })
                dao.upsertSearchResults(r.value.items.mapIndexed { i, t -> SearchResultEntity(key, start + i, t.id) })
                dao.upsertRemoteKey(SearchRemoteKeyEntity(key, r.value.nextCursor, now))
                MediatorResult.Success(endOfPaginationReached = r.value.nextCursor == null)
            }
        }
    }
}

class DomainErrorException(val error: dev.streamforge.core.model.DomainError) : Exception(error.toString())
