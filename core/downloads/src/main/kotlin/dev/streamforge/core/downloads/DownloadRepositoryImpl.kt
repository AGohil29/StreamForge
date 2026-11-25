package dev.streamforge.core.downloads

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.drm.DrmSessionEventListener
import androidx.media3.exoplayer.drm.OfflineLicenseHelper
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.streamforge.core.common.ApplicationScope
import dev.streamforge.core.common.Clock
import dev.streamforge.core.data.toSpec
import dev.streamforge.core.database.dao.DownloadDao
import dev.streamforge.core.database.entity.DownloadEntity
import dev.streamforge.core.domain.repository.DownloadRepository
import dev.streamforge.core.domain.repository.SettingsRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.DownloadItem
import dev.streamforge.core.model.DownloadQuality
import dev.streamforge.core.model.DownloadState
import dev.streamforge.core.model.DrmScheme
import dev.streamforge.core.model.StorageInfo
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.apiCall
import dev.streamforge.core.network.dto.PlaybackDto
import dev.streamforge.core.playback.media3.MediaItemFactory
import dev.streamforge.core.playback.media3.OfflineLicenseLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Two sources, one view: Media3's DownloadIndex owns bytes and transfer state (it survives process
 * death and reboots on its own); Room owns business metadata (profile, expiry, licence, spec).
 * [reconcile] keeps them consistent at startup.
 */
@UnstableApi
@Singleton
class DownloadRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val components: DownloadComponents,
    private val dao: DownloadDao,
    private val api: StreamForgeApi,
    private val settings: SettingsRepository,
    private val json: Json,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope,
) : DownloadRepository, OfflineLicenseLookup {

    private val manager get() = components.manager
    private val keySets = ConcurrentHashMap<String, ByteArray>()
    private val itemFactory = MediaItemFactory(components.infra.clearKeyRegistry)

    init {
        appScope.launch {
            dao.all().forEach { e -> e.drmKeySetId?.let { keySets[e.contentId] = it } }
            reconcile()
        }
        appScope.launch(Dispatchers.Main) {
            settings.settings.map { it.downloadOnWifiOnly }.collect { wifiOnly ->
                manager.requirements = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
            }
        }
    }

    /** Media3 state updates as a flow (listener for state changes + 1 s polling for byte progress). */
    private val media3Downloads: Flow<Map<String, Download>> = callbackFlow {
        suspend fun snapshot(): Map<String, Download> = withContext(Dispatchers.IO) {
            val out = mutableMapOf<String, Download>()
            manager.downloadIndex.getDownloads().use { c -> while (c.moveToNext()) out[c.download.request.id] = c.download }
            manager.currentDownloads.forEach { out[it.request.id] = it } // live progress
            out
        }
        val listener = object : DownloadManager.Listener {
            override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) {
                launch { send(snapshot()) }
            }
            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                launch { send(snapshot()) }
            }
        }
        launch(Dispatchers.Main) { manager.addListener(listener) }
        send(snapshot())
        val poller = launch {
            while (isActive) {
                delay(1_000)
                if (manager.currentDownloads.any { it.state == Download.STATE_DOWNLOADING }) send(snapshot())
            }
        }
        awaitClose {
            poller.cancel()
            appScope.launch(Dispatchers.Main) { manager.removeListener(listener) }
        }
    }.conflate()

    override val downloads: Flow<List<DownloadItem>> = combine(dao.observeAll(), media3Downloads) { entities, m3 ->
        val notMet = manager.notMetRequirements
        entities.map { e -> e.toItem(m3[e.contentId], notMet) }
    }

    override fun download(contentId: String): Flow<DownloadItem?> = downloads.map { l -> l.firstOrNull { it.contentId == contentId } }

    override suspend fun start(contentId: String, profileId: String, quality: DownloadQuality): DataResult<Unit> {
        when (val auth = apiCall { api.authorizeDownload(contentId, profileId) }) {
            is DataResult.Failure -> return auth
            is DataResult.Success -> if (!auth.value.allowed) return DataResult.Failure(DomainError.Forbidden(auth.value.reason))
        }
        val dto = when (val r = apiCall { api.playback(contentId, profileId) }) {
            is DataResult.Failure -> return r
            is DataResult.Success -> r.value
        }
        val spec = dto.toSpec()
        if (!spec.offline.allowed) return DataResult.Failure(DomainError.Forbidden("This title is not available for download"))
        if (context.noBackupFilesDir.usableSpace < MIN_FREE_BYTES) {
            return DataResult.Failure(DomainError.Validation("storage", "Not enough storage. Free up space and try again."))
        }
        val mediaItem = itemFactory.create(spec)
        val (request, keySetId) = try {
            buildRequest(mediaItem, quality, spec.drm.scheme == DrmScheme.WIDEVINE, spec.drm.licenseUrl)
        } catch (e: Exception) {
            Timber.w(e, "Preparing download failed")
            return DataResult.Failure(DomainError.Unknown("Couldn't prepare this download"))
        }
        val now = clock.nowEpochMs()
        dao.upsert(
            DownloadEntity(
                contentId = contentId,
                profileId = profileId,
                titleId = spec.titleId,
                title = spec.title,
                subtitle = spec.subtitle,
                artworkUrl = spec.artworkUrl,
                quality = quality.name,
                requestedAt = now,
                storageExpiresAt = now + spec.offline.storageDays * DAY_MS,
                playbackWindowHours = spec.offline.playbackWindowHours,
                firstPlayedAt = null,
                drmKeySetId = keySetId,
                licenseExpiresAt = null,
                playbackSpecJson = json.encodeToString(PlaybackDto.serializer(), dto),
            ),
        )
        keySetId?.let { keySets[contentId] = it }
        components.setBudgetExhausted(false)
        // Started from a foreground UI action: allowed to start a dataSync FGS on Android 12+.
        DownloadService.sendAddDownload(context, StreamForgeDownloadService::class.java, request, true) // foreground = true
        return DataResult.Success(Unit)
    }

    private suspend fun buildRequest(item: MediaItem, quality: DownloadQuality, widevine: Boolean, licenseUrl: String?): Pair<DownloadRequest, ByteArray?> = withContext(Dispatchers.Main) {
        val helper = DownloadHelper.forMediaItem(context, item, DefaultRenderersFactory(context), components.infra.playbackDataSourceFactory)
        try {
            suspendCancellableCoroutine { cont ->
                helper.prepare(object : DownloadHelper.Callback {
                    override fun onPrepared(helper: DownloadHelper, tracksInfoAvailable: Boolean) = cont.resume(Unit)
                    override fun onPrepareError(helper: DownloadHelper, e: java.io.IOException) = cont.resumeWithException(e)
                })
            }
            val params = DownloadHelper.getDefaultTrackSelectorParameters(context).buildUpon()
                .setMaxVideoSize(Int.MAX_VALUE, quality.maxVideoHeight)
                .setPreferredAudioLanguages(*arrayOf("en"))
                .build()
            for (period in 0 until helper.periodCount) helper.replaceTrackSelections(period, params)
            var keySetId: ByteArray? = null
            if (widevine && licenseUrl != null) {
                keySetId = withContext(Dispatchers.IO) { downloadWidevineLicense(helper, licenseUrl) }
            }
            helper.getDownloadRequest(item.mediaId, null).copyWithKeySetId(keySetId) to keySetId
        } finally {
            helper.release()
        }
    }

    /** Offline Widevine licence (investigation gate M8). Returns null if no DRM format is found or the server refuses. */
    private fun downloadWidevineLicense(helper: DownloadHelper, licenseUrl: String): ByteArray? {
        val format = (0 until helper.periodCount).asSequence()
            .flatMap { p -> helper.getTracks(p).groups.asSequence() }
            .flatMap { g -> (0 until g.length).asSequence().map { g.getTrackFormat(it) } }
            .firstOrNull { it.drmInitData != null } ?: return null
        val licenseHelper = OfflineLicenseHelper.newWidevineInstance(licenseUrl, components.infra.httpDataSourceFactory, DrmSessionEventListener.EventDispatcher())
        return try {
            licenseHelper.downloadLicense(format)
        } catch (e: Exception) {
            Timber.w("Offline Widevine licence refused: ${e.javaClass.simpleName}: ${e.message}")
            null
        } finally {
            licenseHelper.release()
        }
    }

    override suspend fun pause(contentId: String) = DownloadService.sendSetStopReason(context, StreamForgeDownloadService::class.java, contentId, STOP_REASON_USER, false)

    override suspend fun resume(contentId: String) {
        components.setBudgetExhausted(false)
        DownloadService.sendSetStopReason(context, StreamForgeDownloadService::class.java, contentId, Download.STOP_REASON_NONE, false)
    }

    override suspend fun retry(contentId: String) {
        val existing = withContext(Dispatchers.IO) { manager.downloadIndex.getDownload(contentId) } ?: return
        DownloadService.sendAddDownload(context, StreamForgeDownloadService::class.java, existing.request, true)
    }

    override suspend fun remove(contentId: String) {
        DownloadService.sendRemoveDownload(context, StreamForgeDownloadService::class.java, contentId, false)
        dao.get(contentId)?.drmKeySetId?.let { releaseLicense(contentId, it) }
        keySets.remove(contentId)
        dao.delete(contentId)
    }

    private suspend fun releaseLicense(contentId: String, keySetId: ByteArray) = withContext(Dispatchers.IO) {
        val spec = dao.get(contentId)?.let { json.decodeFromString(PlaybackDto.serializer(), it.playbackSpecJson) } ?: return@withContext
        val url = spec.drm.licenseUrl ?: return@withContext
        val helper = OfflineLicenseHelper.newWidevineInstance(url, components.infra.httpDataSourceFactory, DrmSessionEventListener.EventDispatcher())
        runCatching { helper.releaseLicense(keySetId) }.onFailure { Timber.w("Licence release failed: ${it.message}") }
        helper.release()
    }

    override suspend fun storageInfo(): StorageInfo = withContext(Dispatchers.IO) {
        StorageInfo(usedByDownloadsBytes = components.infra.downloadCache.cacheSpace, availableBytes = context.noBackupFilesDir.usableSpace)
    }

    /** Removes downloads past their storage window or playback window. Called by DownloadExpiryWorker. */
    suspend fun removeExpired(): Int {
        val now = clock.nowEpochMs()
        val expired = dao.all().filter { it.isExpired(now) }
        expired.forEach { remove(it.contentId) }
        return expired.size
    }

    /** Startup consistency between Room metadata and Media3's index. */
    suspend fun reconcile() {
        val m3 = withContext(Dispatchers.IO) {
            buildSet { manager.downloadIndex.getDownloads().use { c -> while (c.moveToNext()) add(c.download.request.id) } }
        }
        val entities = dao.all()
        entities.filter { it.contentId !in m3 }.forEach { dao.delete(it.contentId) }
        val known = entities.map { it.contentId }.toSet()
        (m3 - known).forEach { id -> DownloadService.sendRemoveDownload(context, StreamForgeDownloadService::class.java, id, false) }
    }

    // ---- OfflineLicenseLookup (used by playback) ----
    override fun keySetIdFor(contentId: String): ByteArray? = keySets[contentId]

    override suspend fun completedDownload(contentId: String): DownloadRequest? = withContext(Dispatchers.IO) {
        manager.downloadIndex.getDownload(contentId)?.takeIf { it.state == Download.STATE_COMPLETED }?.request
    }

    override fun onPlaybackStarted(contentId: String) {
        appScope.launch { dao.markFirstPlayed(contentId, clock.nowEpochMs()) }
    }

    private fun DownloadEntity.isExpired(now: Long): Boolean {
        val played = firstPlayedAt
        return now > storageExpiresAt || (played != null && now > played + playbackWindowHours * HOUR_MS)
    }

    private fun DownloadEntity.toItem(d: Download?, notMet: Int): DownloadItem {
        val now = clock.nowEpochMs()
        val state = when {
            isExpired(now) -> DownloadState.EXPIRED

            d == null -> DownloadState.QUEUED

            else -> when (d.state) {
                Download.STATE_QUEUED, Download.STATE_RESTARTING -> if (notMet != 0) DownloadState.WAITING_FOR_REQUIREMENTS else DownloadState.QUEUED
                Download.STATE_DOWNLOADING -> if (components.budgetExhausted.value) DownloadState.PAUSED else DownloadState.DOWNLOADING
                Download.STATE_STOPPED -> DownloadState.PAUSED
                Download.STATE_COMPLETED -> DownloadState.COMPLETED
                Download.STATE_FAILED -> DownloadState.FAILED
                Download.STATE_REMOVING -> DownloadState.REMOVING
                else -> DownloadState.QUEUED
            }
        }
        val expiresAt = listOfNotNull(storageExpiresAt, firstPlayedAt?.let { it + playbackWindowHours * HOUR_MS }).minOrNull()
        return DownloadItem(
            contentId = contentId,
            titleId = titleId,
            title = title,
            subtitle = subtitle,
            artworkUrl = artworkUrl,
            state = state,
            percent = d?.percentDownloaded?.takeIf { it >= 0 } ?: if (d?.state == Download.STATE_COMPLETED) 100f else 0f,
            bytesDownloaded = d?.bytesDownloaded ?: 0,
            quality = runCatching { DownloadQuality.valueOf(quality) }.getOrDefault(DownloadQuality.STANDARD),
            expiresAtEpochMs = expiresAt,
            failureReason = if (d?.state == Download.STATE_FAILED) {
                "Download failed. Tap retry."
            } else if (components.budgetExhausted.value) {
                "Paused by Android's background limit. Open the app to resume."
            } else {
                null
            },
        )
    }

    companion object {
        const val STOP_REASON_USER = 1
        private const val MIN_FREE_BYTES = 200L * 1024 * 1024
        private const val DAY_MS = 24 * 60 * 60_000L
        private const val HOUR_MS = 60 * 60_000L
    }
}
