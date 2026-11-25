package dev.streamforge.core.playback.media3

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.streamforge.core.domain.repository.DevControls
import dev.streamforge.core.network.di.MediaClient
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared Media3 plumbing used by both playback and downloads so they agree on cache, network stack
 * and DRM. The download cache lives in noBackupFilesDir (app-private, never backed up, not evicted
 * by the OS like cacheDir) and never evicts on its own — expiry is a product rule (DownloadsExpiry).
 */
@UnstableApi
@Singleton
class MediaInfrastructure @Inject constructor(
    @ApplicationContext private val context: Context,
    @MediaClient private val okHttp: OkHttpClient,
    private val devControls: Optional<DevControls>,
) {
    val databaseProvider by lazy { StandaloneDatabaseProvider(context) }

    val downloadCache: Cache by lazy {
        SimpleCache(File(context.noBackupFilesDir, "media-downloads"), NoOpCacheEvictor(), databaseProvider)
    }

    /** Network data source; debug builds can inject media failures to exercise recovery (labelled in QoE). */
    val httpDataSourceFactory: HttpDataSource.Factory by lazy {
        OkHttpDataSource.Factory(okHttp).setUserAgent("StreamForge/1.0 (Android; Media3)")
    }

    private val upstreamFactory: DataSource.Factory by lazy {
        val controls = devControls.orElse(null)
        if (controls == null) httpDataSourceFactory else FaultInjectingDataSource.Factory(httpDataSourceFactory) { controls.mediaFaults.value.failMediaRequests }
    }

    /** Reads downloaded segments from the download cache, everything else from the network. Read-only. */
    val playbackDataSourceFactory: DataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    val clearKeyRegistry = ClearKeyRegistry()

    val drmSessionManagerProvider: DrmSessionManagerProvider by lazy {
        val default = DefaultDrmSessionManagerProvider().apply { setDrmHttpDataSourceFactory(httpDataSourceFactory) }
        DrmSessionManagerProvider { item: MediaItem ->
            val keys = clearKeyRegistry.keysFor(item.mediaId)
            if (item.localConfiguration?.drmConfiguration?.scheme == C.CLEARKEY_UUID && keys != null) {
                DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                    .build(LocalMediaDrmCallback(keys))
            } else {
                default.get(item)
            }
        }
    }

    val loadErrorHandlingPolicy: LoadErrorHandlingPolicy = StreamForgeLoadErrorPolicy()

    val mediaSourceFactory: MediaSource.Factory by lazy {
        DefaultMediaSourceFactory(playbackDataSourceFactory)
            .setDrmSessionManagerProvider(drmSessionManagerProvider)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
    }

    @Suppress("unused")
    private val dashFactoryForDownloads: DashMediaSource.Factory by lazy { DashMediaSource.Factory(playbackDataSourceFactory) }
}

/** Keys arrive per content from the entitlement API; registry is keyed by mediaId. */
class ClearKeyRegistry {
    private val keys = ConcurrentHashMap<String, ByteArray>()
    fun register(mediaId: String, json: ByteArray) {
        keys[mediaId] = json
    }
    fun keysFor(mediaId: String): ByteArray? = keys[mediaId]
}

private const val MIN_LOADABLE_RETRIES = 3

/**
 * Chunk-level retries before ExoPlayer surfaces a fatal error: a few quick retries with capped
 * backoff. Longer outages become PlaybackExceptions handled by RecoveryPolicy (spec §8).
 */
@UnstableApi
class StreamForgeLoadErrorPolicy : DefaultLoadErrorHandlingPolicy(MIN_LOADABLE_RETRIES) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val base = super.getRetryDelayMsFor(loadErrorInfo)
        return if (base == C.TIME_UNSET) base else minOf(base, 2_000L)
    }
}

/** Wraps the network source and throws when media faults are enabled in dev tools. */
@UnstableApi
class FaultInjectingDataSource(private val upstream: DataSource, private val shouldFail: () -> Boolean) : DataSource by upstream {
    override fun open(dataSpec: DataSpec): Long {
        if (shouldFail()) {
            throw HttpDataSource.HttpDataSourceException(
                IOException("Simulated media network failure (dev tools)"),
                dataSpec,
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN,
            )
        }
        return upstream.open(dataSpec)
    }

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    class Factory(private val upstream: DataSource.Factory, private val shouldFail: () -> Boolean) : DataSource.Factory {
        override fun createDataSource(): DataSource = FaultInjectingDataSource(upstream.createDataSource(), shouldFail)
    }
}
