package dev.streamforge.core.downloads

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadService
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.domain.repository.DownloadRepository
import dev.streamforge.core.playback.media3.OfflineLicenseLookup
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
abstract class DownloadsModule {
    @Binds abstract fun repository(impl: DownloadRepositoryImpl): DownloadRepository

    @Binds abstract fun offlineLicenses(impl: DownloadRepositoryImpl): OfflineLicenseLookup
}

/** Daily sweep of expired downloads (storage window or 48 h playback window). */
@UnstableApi
@HiltWorker
class DownloadExpiryWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: DownloadRepositoryImpl,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val removed = repository.removeExpired()
        Timber.i("Download expiry sweep removed $removed item(s)")
        return Result.success()
    }
}

/**
 * Registered on the process lifecycle by the app. On foreground: schedule the expiry sweep and, if
 * Android 15's dataSync budget stopped us, resume downloads (the budget resets on foreground).
 */
@UnstableApi
@Singleton
class DownloadsLifecycleObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val components: DownloadComponents,
    @Suppress("unused") private val repository: DownloadRepositoryImpl, // eager init → reconcile at startup
) : DefaultLifecycleObserver {
    override fun onStart(owner: LifecycleOwner) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "sf-download-expiry",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DownloadExpiryWorker>(1, TimeUnit.DAYS).build(),
        )
        if (components.budgetExhausted.value) {
            components.setBudgetExhausted(false)
            DownloadService.sendResumeDownloads(context, StreamForgeDownloadService::class.java, false)
        }
    }
}
