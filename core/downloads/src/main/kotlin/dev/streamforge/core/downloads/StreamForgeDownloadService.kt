package dev.streamforge.core.downloads

import android.app.Notification
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import androidx.media3.exoplayer.workmanager.WorkManagerScheduler
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import timber.log.Timber

/**
 * Media3 DownloadService running as a `dataSync` foreground service.
 *
 * Android 15+ limits dataSync services to 6 h per 24 h and then calls [onTimeout]. Media3 does not
 * handle that callback, so we do (D4): pause all downloads (progress is kept in the cache), flag the
 * condition for the UI and stop immediately. The budget resets when the user brings the app to the
 * foreground, where DownloadsLifecycleObserver resumes downloads.
 */
@UnstableApi
@AndroidEntryPoint
class StreamForgeDownloadService : DownloadService(
    DownloadComponents.NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    DownloadComponents.CHANNEL_ID,
    R.string.sf_download_channel,
    0,
) {
    @Inject lateinit var components: DownloadComponents

    override fun getDownloadManager(): DownloadManager = components.manager

    override fun getScheduler(): Scheduler = WorkManagerScheduler(this, "sf-download-requirements")

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        components.notificationHelper.buildProgressNotification(this, R.drawable.ic_sf_download, null, null, downloads, notMetRequirements)

    override fun onTimeout(startId: Int, fgsType: Int) {
        Timber.w("dataSync foreground-service budget exhausted (Android 15+); pausing downloads")
        components.manager.pauseDownloads()
        components.setBudgetExhausted(true)
        stopSelf()
    }
}
