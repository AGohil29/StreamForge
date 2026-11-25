package dev.streamforge.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.streamforge.core.database.entity.AnalyticsOutboxEntity
import dev.streamforge.core.database.entity.DownloadEntity
import dev.streamforge.core.database.entity.QoeEventEntity
import dev.streamforge.core.database.entity.QoeSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download ORDER BY requestedAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM download")
    suspend fun all(): List<DownloadEntity>

    @Query("SELECT * FROM download WHERE contentId = :contentId")
    suspend fun get(contentId: String): DownloadEntity?

    @Upsert suspend fun upsert(entity: DownloadEntity)

    @Query("DELETE FROM download WHERE contentId = :contentId")
    suspend fun delete(contentId: String)

    @Query("UPDATE download SET firstPlayedAt = :at WHERE contentId = :contentId AND firstPlayedAt IS NULL")
    suspend fun markFirstPlayed(contentId: String, at: Long)
}

@Dao
interface QoeDao {
    @Upsert suspend fun upsertSession(session: QoeSessionEntity)

    @Upsert suspend fun insertEvents(events: List<QoeEventEntity>)

    @Query("SELECT * FROM qoe_session ORDER BY startedAt DESC LIMIT :limit")
    fun observeSessions(limit: Int): Flow<List<QoeSessionEntity>>

    @Query("SELECT * FROM qoe_session WHERE sessionId = :id")
    suspend fun session(id: String): QoeSessionEntity?

    @Query("SELECT * FROM qoe_event WHERE sessionId = :id ORDER BY seq")
    suspend fun events(id: String): List<QoeEventEntity>

    @Query("SELECT COALESCE(MAX(seq), -1) FROM qoe_event WHERE sessionId = :id")
    suspend fun maxSeq(id: String): Int

    /** Retention: keep the most recent [keep] sessions. */
    @Query("DELETE FROM qoe_session WHERE sessionId NOT IN (SELECT sessionId FROM qoe_session ORDER BY startedAt DESC LIMIT :keep)")
    suspend fun trimSessions(keep: Int)

    @Query("DELETE FROM qoe_event WHERE sessionId NOT IN (SELECT sessionId FROM qoe_session)")
    suspend fun trimOrphanEvents()

    @Upsert suspend fun enqueueOutbox(item: AnalyticsOutboxEntity)

    @Query("SELECT * FROM analytics_outbox ORDER BY id LIMIT :limit")
    suspend fun outbox(limit: Int): List<AnalyticsOutboxEntity>

    @Query("DELETE FROM analytics_outbox WHERE id IN (:ids)")
    suspend fun deleteOutbox(ids: List<Long>)

    @Query("UPDATE analytics_outbox SET attempts = attempts + 1 WHERE id IN (:ids)")
    suspend fun bumpAttempts(ids: List<Long>)
}
