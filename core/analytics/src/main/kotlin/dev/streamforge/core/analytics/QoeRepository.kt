package dev.streamforge.core.analytics

import kotlinx.coroutines.flow.Flow

data class QoeSessionRecord(val context: QoeSessionContext, val summary: QoeSummary?)

/** Persistence + read model for QoE. Written by the playback engine, read by the dev dashboard. */
interface QoeRepository {
    suspend fun startSession(context: QoeSessionContext)
    suspend fun appendEvents(sessionId: String, events: List<QoeEvent>)
    suspend fun endSession(sessionId: String)
    fun sessions(limit: Int = 100): Flow<List<QoeSessionRecord>>
    suspend fun exportJson(): String
}

/** JSON export format (one entry per session, raw events included for offline analysis). */
@kotlinx.serialization.Serializable
data class QoeSessionExport(val context: QoeSessionContext, val summary: QoeSummary?, val events: List<QoeEvent>)
