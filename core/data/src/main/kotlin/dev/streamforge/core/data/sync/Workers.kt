package dev.streamforge.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.streamforge.core.database.dao.ProgressDao
import dev.streamforge.core.database.dao.QoeDao
import dev.streamforge.core.database.dao.WatchlistDao
import dev.streamforge.core.database.entity.SyncState
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.apiCall
import dev.streamforge.core.network.dto.AnalyticsBatchDto
import dev.streamforge.core.network.dto.ProgressDto
import timber.log.Timber

/**
 * Pushes pending watchlist and progress changes. Transient failures retry with backoff;
 * permanent failures (4xx) roll back optimistic watchlist writes so the UI converges on server truth.
 */
@HiltWorker
class UserDataSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val api: StreamForgeApi,
    private val watchlist: WatchlistDao,
    private val progress: ProgressDao,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        var transientFailure = false
        for (item in watchlist.pending()) {
            val r = when (item.syncState) {
                SyncState.PENDING_UPSERT -> apiCall { api.addToWatchlist(item.profileId, item.titleId) }
                SyncState.PENDING_DELETE -> apiCall { api.removeFromWatchlist(item.profileId, item.titleId) }
                SyncState.SYNCED -> continue
            }
            when {
                r is DataResult.Success && item.syncState == SyncState.PENDING_DELETE -> watchlist.delete(item.profileId, item.titleId)

                r is DataResult.Success -> watchlist.setSyncState(item.profileId, item.titleId, SyncState.SYNCED)

                (r as DataResult.Failure).error.retryable -> transientFailure = true

                else -> {
                    Timber.w("Watchlist change rejected (${r.error}); rolling back")
                    if (item.syncState == SyncState.PENDING_UPSERT) {
                        watchlist.delete(item.profileId, item.titleId)
                    } else {
                        watchlist.setSyncState(item.profileId, item.titleId, SyncState.SYNCED)
                    }
                }
            }
        }
        for (p in progress.pending()) {
            val r = apiCall { api.putProgress(p.profileId, p.contentId, ProgressDto(p.titleId, p.positionMs, p.durationMs, p.completed, p.updatedAt)) }
            when {
                r is DataResult.Success -> progress.markSynced(p.profileId, p.contentId, p.updatedAt)
                (r as DataResult.Failure).error.retryable || r.error == DomainError.Unauthorized -> transientFailure = true
                else -> progress.markSynced(p.profileId, p.contentId, p.updatedAt) // permanent: drop, local copy remains
            }
        }
        return if (transientFailure && runAttemptCount < 5) Result.retry() else Result.success()
    }
}

@HiltWorker
class AnalyticsUploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val api: StreamForgeApi,
    private val qoe: QoeDao,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val batch = qoe.outbox(limit = 50)
        if (batch.isEmpty()) return Result.success()
        return when (val r = apiCall { api.uploadAnalytics(AnalyticsBatchDto(batch.map { it.payloadJson })) }) {
            is DataResult.Success -> {
                qoe.deleteOutbox(batch.map { it.id })
                Result.success()
            }

            is DataResult.Failure -> {
                qoe.bumpAttempts(batch.map { it.id })
                if (r.error.retryable && runAttemptCount < 5) Result.retry() else Result.success()
            }
        }
    }
}
