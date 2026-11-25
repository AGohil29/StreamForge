package dev.streamforge.core.downloads

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.scheduler.Requirements
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.streamforge.core.playback.media3.MediaInfrastructure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

@UnstableApi
@Singleton
class DownloadComponents @Inject constructor(
    @ApplicationContext private val context: Context,
    val infra: MediaInfrastructure,
) {
    val manager: DownloadManager by lazy {
        DownloadManager(context, infra.databaseProvider, infra.downloadCache, infra.httpDataSourceFactory, Executors.newFixedThreadPool(2)).apply {
            maxParallelDownloads = 2
            requirements = Requirements(Requirements.NETWORK_UNMETERED)
        }
    }

    val notificationHelper by lazy { DownloadNotificationHelper(context, CHANNEL_ID) }

    /** Set when Android 15+ timed out our dataSync service; downloads resume when the app is foregrounded. */
    private val _budgetExhausted = MutableStateFlow(false)
    val budgetExhausted: StateFlow<Boolean> = _budgetExhausted
    fun setBudgetExhausted(value: Boolean) {
        _budgetExhausted.value = value
    }

    companion object {
        const val CHANNEL_ID = "sf_downloads"
        const val NOTIFICATION_ID = 0x5F01
    }
}
