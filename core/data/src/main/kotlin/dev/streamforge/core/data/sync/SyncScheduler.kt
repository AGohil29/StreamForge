package dev.streamforge.core.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Owns every WorkManager request name so scheduling policy lives in one place. */
@Singleton
class SyncScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val wm get() = WorkManager.getInstance(context)
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun syncUserDataNow() = enqueueUserSync(delaySeconds = 0)

    /** Progress writes are frequent; coalesce them into one sync a few seconds later. */
    fun syncUserDataSoon() = enqueueUserSync(delaySeconds = 15, policy = ExistingWorkPolicy.KEEP)

    private fun enqueueUserSync(delaySeconds: Long, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        wm.enqueueUniqueWork(
            USER_SYNC,
            policy,
            OneTimeWorkRequestBuilder<UserDataSyncWorker>()
                .setConstraints(online)
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build(),
        )
    }

    fun uploadAnalyticsSoon() {
        wm.enqueueUniqueWork(
            ANALYTICS_UPLOAD,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<AnalyticsUploadWorker>()
                .setConstraints(online)
                .setInitialDelay(30, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build(),
        )
    }

    fun schedulePeriodic() {
        wm.enqueueUniquePeriodicWork(
            PERIODIC_SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UserDataSyncWorker>(6, TimeUnit.HOURS).setConstraints(online).build(),
        )
    }

    fun cancelAll() {
        listOf(USER_SYNC, ANALYTICS_UPLOAD, PERIODIC_SYNC).forEach { wm.cancelUniqueWork(it) }
    }

    companion object {
        const val USER_SYNC = "sf-user-sync"
        const val ANALYTICS_UPLOAD = "sf-analytics-upload"
        const val PERIODIC_SYNC = "sf-periodic-sync"
    }
}
