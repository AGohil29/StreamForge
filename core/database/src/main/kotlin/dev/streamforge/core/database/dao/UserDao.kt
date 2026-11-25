package dev.streamforge.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.streamforge.core.database.entity.PlaybackProgressEntity
import dev.streamforge.core.database.entity.ProfileEntity
import dev.streamforge.core.database.entity.ProgressWithTitle
import dev.streamforge.core.database.entity.SyncState
import dev.streamforge.core.database.entity.TitleEntity
import dev.streamforge.core.database.entity.WatchlistEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile ORDER BY position")
    fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profile WHERE id = :id")
    fun observeProfile(id: String): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile WHERE id = :id")
    suspend fun profile(id: String): ProfileEntity?

    @Upsert suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profile WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM profile")
    suspend fun clear()

    @Upsert suspend fun upsertAll(profiles: List<ProfileEntity>)

    /** Server list wins for identity; local playback preferences survive a refresh. */
    @Transaction
    suspend fun replaceAll(profiles: List<ProfileEntity>) {
        val existing = profiles.mapNotNull { profile(it.id) }.associateBy { it.id }
        clear()
        upsertAll(
            profiles.map { p ->
                existing[p.id]?.let { old ->
                    p.copy(
                        audioLanguage = old.audioLanguage,
                        subtitleLanguage = old.subtitleLanguage,
                        subtitlesEnabled = old.subtitlesEnabled,
                        autoplayNext = old.autoplayNext,
                        cellularDataSaver = old.cellularDataSaver,
                    )
                } ?: p
            },
        )
    }
}

@Dao
interface WatchlistDao {
    @Query(
        """SELECT t.* FROM watchlist w JOIN title t ON t.id = w.titleId
           WHERE w.profileId = :profileId AND w.syncState != 'PENDING_DELETE' ORDER BY w.addedAt DESC""",
    )
    fun observeWatchlist(profileId: String): Flow<List<TitleEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE profileId = :profileId AND titleId = :titleId AND syncState != 'PENDING_DELETE')")
    fun observeContains(profileId: String, titleId: String): Flow<Boolean>

    @Query("SELECT * FROM watchlist WHERE profileId = :profileId AND titleId = :titleId")
    suspend fun entry(profileId: String, titleId: String): WatchlistEntity?

    @Upsert suspend fun upsert(entity: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE profileId = :profileId AND titleId = :titleId")
    suspend fun delete(profileId: String, titleId: String)

    @Query("SELECT * FROM watchlist WHERE syncState != 'SYNCED'")
    suspend fun pending(): List<WatchlistEntity>

    @Query("UPDATE watchlist SET syncState = :state WHERE profileId = :profileId AND titleId = :titleId")
    suspend fun setSyncState(profileId: String, titleId: String, state: SyncState)
}

@Dao
interface ProgressDao {
    @Upsert suspend fun upsert(entity: PlaybackProgressEntity)

    @Query("SELECT * FROM playback_progress WHERE profileId = :profileId AND contentId = :contentId")
    fun observe(profileId: String, contentId: String): Flow<PlaybackProgressEntity?>

    @Query("SELECT * FROM playback_progress WHERE profileId = :profileId AND contentId = :contentId")
    suspend fun get(profileId: String, contentId: String): PlaybackProgressEntity?

    @Query("SELECT * FROM playback_progress WHERE profileId = :profileId AND titleId = :titleId")
    fun observeForTitle(profileId: String, titleId: String): Flow<List<PlaybackProgressEntity>>

    /** Continue watching: latest unfinished item per title, most recent first. */
    @Query(
        """SELECT p.*, t.id AS t_id, t.type AS t_type, t.name AS t_name, t.year AS t_year, t.maturityLabel AS t_maturityLabel,
           t.maturityRank AS t_maturityRank, t.posterUrl AS t_posterUrl, t.backdropUrl AS t_backdropUrl,
           t.genreIds AS t_genreIds, t.runtimeMinutes AS t_runtimeMinutes, t.synopsis AS t_synopsis, t.cast AS t_cast,
           t.attribution AS t_attribution, t.detailsFetchedAt AS t_detailsFetchedAt, t.updatedAt AS t_updatedAt
           FROM playback_progress p JOIN title t ON t.id = p.titleId
           WHERE p.profileId = :profileId AND p.completed = 0 AND p.positionMs > 0 AND t.maturityRank <= :maxRank
             AND p.updatedAt = (SELECT MAX(p2.updatedAt) FROM playback_progress p2 WHERE p2.profileId = p.profileId AND p2.titleId = p.titleId)
           ORDER BY p.updatedAt DESC LIMIT 20""",
    )
    fun observeContinueWatching(profileId: String, maxRank: Int): Flow<List<ProgressWithTitle>>

    @Query(
        """SELECT DISTINCT t.* FROM playback_progress p JOIN title t ON t.id = p.titleId
           WHERE p.profileId = :profileId ORDER BY p.updatedAt DESC LIMIT 50""",
    )
    fun observeHistory(profileId: String): Flow<List<TitleEntity>>

    @Query("SELECT * FROM playback_progress WHERE syncState != 'SYNCED'")
    suspend fun pending(): List<PlaybackProgressEntity>

    @Query("UPDATE playback_progress SET syncState = 'SYNCED' WHERE profileId = :profileId AND contentId = :contentId AND updatedAt = :updatedAt")
    suspend fun markSynced(profileId: String, contentId: String, updatedAt: Long)
}
