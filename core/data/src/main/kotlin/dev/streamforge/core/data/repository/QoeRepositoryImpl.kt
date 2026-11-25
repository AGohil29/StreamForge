package dev.streamforge.core.data.repository

import dev.streamforge.core.analytics.QoeCalculator
import dev.streamforge.core.analytics.QoeEvent
import dev.streamforge.core.analytics.QoeRepository
import dev.streamforge.core.analytics.QoeSessionContext
import dev.streamforge.core.analytics.QoeSessionExport
import dev.streamforge.core.analytics.QoeSessionRecord
import dev.streamforge.core.analytics.QoeSummary
import dev.streamforge.core.common.Clock
import dev.streamforge.core.data.sync.SyncScheduler
import dev.streamforge.core.database.dao.QoeDao
import dev.streamforge.core.database.entity.AnalyticsOutboxEntity
import dev.streamforge.core.database.entity.QoeEventEntity
import dev.streamforge.core.database.entity.QoeSessionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QoeRepositoryImpl @Inject constructor(
    private val dao: QoeDao,
    private val json: Json,
    private val clock: Clock,
    private val sync: SyncScheduler,
) : QoeRepository {
    private val mutex = Mutex()

    override suspend fun startSession(context: QoeSessionContext) {
        dao.upsertSession(
            QoeSessionEntity(
                sessionId = context.sessionId,
                contentId = context.contentId,
                startedAt = context.startedAtEpochMs,
                contextJson = json.encodeToString(QoeSessionContext.serializer(), context),
                summaryJson = null,
                isEmulator = context.isEmulator,
                faultInjection = context.faultInjectionActive,
            ),
        )
        dao.trimSessions(keep = 200)
        dao.trimOrphanEvents()
    }

    override suspend fun appendEvents(sessionId: String, events: List<QoeEvent>) = mutex.withLock {
        if (events.isEmpty()) return@withLock
        val start = dao.maxSeq(sessionId) + 1
        dao.insertEvents(events.mapIndexed { i, e -> QoeEventEntity(sessionId, start + i, e.atMs, json.encodeToString(QoeEvent.serializer(), e)) })
    }

    override suspend fun endSession(sessionId: String) {
        val session = dao.session(sessionId) ?: return
        val events = dao.events(sessionId).map { json.decodeFromString(QoeEvent.serializer(), it.payloadJson) }
        val summary = QoeCalculator.summarize(events)
        val summaryJson = json.encodeToString(QoeSummary.serializer(), summary)
        dao.upsertSession(session.copy(summaryJson = summaryJson))
        dao.enqueueOutbox(AnalyticsOutboxEntity(payloadJson = """{"context":${session.contextJson},"summary":$summaryJson}""", createdAt = clock.nowEpochMs()))
        sync.uploadAnalyticsSoon()
    }

    override fun sessions(limit: Int): Flow<List<QoeSessionRecord>> = dao.observeSessions(limit).map { rows ->
        rows.map { row ->
            QoeSessionRecord(
                context = json.decodeFromString(QoeSessionContext.serializer(), row.contextJson),
                summary = row.summaryJson?.let { json.decodeFromString(QoeSummary.serializer(), it) },
            )
        }
    }

    override suspend fun exportJson(): String {
        val sessions = dao.observeSessionsOnce()
        val exported = sessions.map { row ->
            QoeSessionExport(
                context = json.decodeFromString(QoeSessionContext.serializer(), row.contextJson),
                summary = row.summaryJson?.let { json.decodeFromString(QoeSummary.serializer(), it) },
                events = dao.events(row.sessionId).map { json.decodeFromString(QoeEvent.serializer(), it.payloadJson) },
            )
        }
        return Json {
            prettyPrint = true
            encodeDefaults = true
        }.encodeToString(ListSerializer(QoeSessionExport.serializer()), exported)
    }

    private suspend fun QoeDao.observeSessionsOnce(): List<QoeSessionEntity> = observeSessions(200).first()
}
