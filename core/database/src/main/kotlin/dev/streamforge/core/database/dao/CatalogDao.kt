package dev.streamforge.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.streamforge.core.database.entity.EpisodeEntity
import dev.streamforge.core.database.entity.GenreEntity
import dev.streamforge.core.database.entity.HomeMetaEntity
import dev.streamforge.core.database.entity.RailEntity
import dev.streamforge.core.database.entity.RailItemEntity
import dev.streamforge.core.database.entity.RailItemWithTitle
import dev.streamforge.core.database.entity.RelatedEntity
import dev.streamforge.core.database.entity.SearchRemoteKeyEntity
import dev.streamforge.core.database.entity.SearchResultEntity
import dev.streamforge.core.database.entity.TitleEntity
import dev.streamforge.core.database.entity.TitleGenreEntity
import kotlinx.coroutines.flow.Flow

private const val TITLE_COLUMNS = """
    t.id AS t_id, t.type AS t_type, t.name AS t_name, t.year AS t_year, t.maturityLabel AS t_maturityLabel,
    t.maturityRank AS t_maturityRank, t.posterUrl AS t_posterUrl, t.backdropUrl AS t_backdropUrl,
    t.genreIds AS t_genreIds, t.runtimeMinutes AS t_runtimeMinutes, t.synopsis AS t_synopsis, t.cast AS t_cast,
    t.attribution AS t_attribution, t.detailsFetchedAt AS t_detailsFetchedAt, t.updatedAt AS t_updatedAt
"""

@Dao
interface CatalogDao {
    // ---- titles ----
    /** Summary upserts must not wipe details fetched earlier, so details columns are merged in SQL. */
    @Upsert suspend fun upsertTitlesRaw(titles: List<TitleEntity>)

    @Query("SELECT * FROM title WHERE id IN (:ids)")
    suspend fun titlesByIds(ids: List<String>): List<TitleEntity>

    @Transaction
    suspend fun upsertSummaries(titles: List<TitleEntity>) {
        val existing = titlesByIds(titles.map { it.id }).associateBy { it.id }
        upsertTitlesRaw(
            titles.map { incoming ->
                val old = existing[incoming.id] ?: return@map incoming
                incoming.copy(
                    synopsis = incoming.synopsis ?: old.synopsis,
                    cast = incoming.cast ?: old.cast,
                    attribution = incoming.attribution ?: old.attribution,
                    detailsFetchedAt = incoming.detailsFetchedAt ?: old.detailsFetchedAt,
                )
            },
        )
    }

    @Upsert suspend fun upsertTitleGenres(links: List<TitleGenreEntity>)

    @Query("SELECT * FROM title WHERE id = :id AND maturityRank <= :maxRank")
    fun observeTitle(id: String, maxRank: Int): Flow<TitleEntity?>

    @Query("SELECT * FROM episode WHERE titleId = :titleId ORDER BY seasonNumber, number")
    fun observeEpisodes(titleId: String): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episode WHERE id = :id")
    suspend fun episode(id: String): EpisodeEntity?

    @Query("DELETE FROM episode WHERE titleId = :titleId")
    suspend fun deleteEpisodes(titleId: String)

    @Upsert suspend fun upsertEpisodes(episodes: List<EpisodeEntity>)

    @Transaction
    suspend fun replaceEpisodes(titleId: String, episodes: List<EpisodeEntity>) {
        deleteEpisodes(titleId)
        upsertEpisodes(episodes)
    }

    // ---- genres ----
    @Query("SELECT * FROM genre ORDER BY position")
    fun observeGenres(): Flow<List<GenreEntity>>

    @Upsert suspend fun upsertGenres(genres: List<GenreEntity>)

    // ---- home ----
    @Query("SELECT * FROM home_meta WHERE profileId = :profileId")
    fun observeHomeMeta(profileId: String): Flow<HomeMetaEntity?>

    @Query("SELECT * FROM home_meta WHERE profileId = :profileId")
    suspend fun homeMeta(profileId: String): HomeMetaEntity?

    @Query("SELECT * FROM rail WHERE profileId = :profileId ORDER BY position")
    fun observeRails(profileId: String): Flow<List<RailEntity>>

    @Query(
        """SELECT ri.railId AS railId, ri.position AS position, $TITLE_COLUMNS
           FROM rail_item ri JOIN title t ON t.id = ri.titleId
           WHERE ri.profileId = :profileId ORDER BY ri.railId, ri.position""",
    )
    fun observeRailItems(profileId: String): Flow<List<RailItemWithTitle>>

    @Query("SELECT * FROM title WHERE id = :id")
    suspend fun title(id: String): TitleEntity?

    @Query("SELECT * FROM title WHERE id = :id")
    fun observeTitleUnfiltered(id: String): Flow<TitleEntity?>

    @Query("DELETE FROM rail WHERE profileId = :profileId")
    suspend fun deleteRails(profileId: String)

    @Query("DELETE FROM rail_item WHERE profileId = :profileId")
    suspend fun deleteRailItems(profileId: String)

    @Upsert suspend fun upsertRails(rails: List<RailEntity>)

    @Upsert suspend fun upsertRailItems(items: List<RailItemEntity>)

    @Upsert suspend fun upsertHomeMeta(meta: HomeMetaEntity)

    /** Atomic swap so observers never see a half-written home feed. */
    @Transaction
    suspend fun replaceHome(profileId: String, meta: HomeMetaEntity, rails: List<RailEntity>, items: List<RailItemEntity>) {
        deleteRailItems(profileId)
        deleteRails(profileId)
        upsertRails(rails)
        upsertRailItems(items)
        upsertHomeMeta(meta)
    }

    // ---- related ----
    @Query(
        """SELECT t.* FROM related r JOIN title t ON t.id = r.relatedId
           WHERE r.titleId = :titleId AND t.maturityRank <= :maxRank ORDER BY r.position""",
    )
    fun observeRelated(titleId: String, maxRank: Int): Flow<List<TitleEntity>>

    @Query("DELETE FROM related WHERE titleId = :titleId")
    suspend fun deleteRelated(titleId: String)

    @Upsert suspend fun upsertRelated(items: List<RelatedEntity>)

    @Transaction
    suspend fun replaceRelated(titleId: String, items: List<RelatedEntity>) {
        deleteRelated(titleId)
        upsertRelated(items)
    }

    // ---- search (Paging 3 + RemoteMediator) ----
    @Query(
        """SELECT t.* FROM search_result s JOIN title t ON t.id = s.titleId
           WHERE s.queryKey = :queryKey AND t.maturityRank <= :maxRank ORDER BY s.position""",
    )
    fun searchPagingSource(queryKey: String, maxRank: Int): PagingSource<Int, TitleEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM search_result WHERE queryKey = :queryKey")
    suspend fun maxSearchPosition(queryKey: String): Int

    @Upsert suspend fun upsertSearchResults(items: List<SearchResultEntity>)

    @Query("DELETE FROM search_result WHERE queryKey = :queryKey")
    suspend fun clearSearch(queryKey: String)

    @Query("SELECT * FROM search_remote_key WHERE queryKey = :queryKey")
    suspend fun remoteKey(queryKey: String): SearchRemoteKeyEntity?

    @Upsert suspend fun upsertRemoteKey(key: SearchRemoteKeyEntity)

    @Query("DELETE FROM search_remote_key WHERE queryKey = :queryKey")
    suspend fun clearRemoteKey(queryKey: String)
}
