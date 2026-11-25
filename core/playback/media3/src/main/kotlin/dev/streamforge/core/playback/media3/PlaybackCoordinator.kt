package dev.streamforge.core.playback.media3

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.streamforge.core.analytics.EndReason
import dev.streamforge.core.analytics.QoeRepository
import dev.streamforge.core.analytics.QoeSessionContext
import dev.streamforge.core.common.ApplicationScope
import dev.streamforge.core.common.Clock
import dev.streamforge.core.domain.repository.BackendFaultConfig
import dev.streamforge.core.domain.repository.DevControls
import dev.streamforge.core.domain.repository.MediaFaultConfig
import dev.streamforge.core.domain.repository.NetworkMonitor
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.PlaybackRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.DrmScheme
import dev.streamforge.core.model.NetworkTransport
import dev.streamforge.core.model.PlaybackProgress
import dev.streamforge.core.model.PlaybackSpec
import dev.streamforge.core.model.Profile
import dev.streamforge.core.playback.DeviceMediaInfo
import dev.streamforge.core.playback.MachineState
import dev.streamforge.core.playback.PlaybackEffect
import dev.streamforge.core.playback.PlaybackErrorCategory
import dev.streamforge.core.playback.PlaybackErrorInfo
import dev.streamforge.core.playback.PlaybackEvent
import dev.streamforge.core.playback.PlaybackPhase
import dev.streamforge.core.playback.PlaybackStateMachine
import dev.streamforge.core.playback.StatsForNerds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.Optional
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Session-side state the UI cannot get from a MediaController (state machine phase, stats, spec). */
data class SessionSideState(
    val phase: PlaybackPhase = PlaybackPhase.Idle,
    val contentId: String? = null,
    val spec: PlaybackSpec? = null,
    val stats: StatsForNerds = StatsForNerds(),
)

/**
 * Owns playback policy on the service side: resolution of content ids into MediaItems, the state
 * machine, recovery effects, QoE collection, progress persistence and network policy.
 * Main-thread confined (Media3 1.11 session threading rules, D2).
 */
@UnstableApi
@Singleton
class PlaybackCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val infra: MediaInfrastructure,
    private val components: PlaybackComponents,
    private val playbackRepository: PlaybackRepository,
    private val profiles: ProfileRepository,
    private val progressRepository: PlaybackProgressRepository,
    private val network: NetworkMonitor,
    private val qoeRepository: QoeRepository,
    private val deviceInfo: DeviceMediaInfo,
    private val devControls: Optional<DevControls>,
    private val offlineLicenses: Optional<OfflineLicenseLookup>,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val main = MainScope()
    val itemFactory = MediaItemFactory(infra.clearKeyRegistry)

    private data class Resolved(val spec: PlaybackSpec, val item: MediaItem, val atMs: Long)

    private val resolved = LinkedHashMap<String, Resolved>()
    private val machine = PlaybackStateMachine()
    private var machineState = MachineState()
    private val _state = MutableStateFlow(SessionSideState())
    val state: StateFlow<SessionSideState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var collector: QoeCollector? = null
    private var retryJob: Job? = null
    private var tickerJob: Job? = null
    private var networkJob: Job? = null
    private var lastKnownPositionMs: Long = 0
    private var currentProfile: Profile? = null
    private var lastSavedAt = 0L
    private var pendingPreloadHit: Boolean? = null

    /** Content currently loaded in the player; the preload coordinator must not evict it. */
    val currentContentId: String? get() = _state.value.contentId

    // ---------------------------------------------------------------- lifecycle
    fun attach(exo: ExoPlayer) {
        player = exo
        exo.addListener(playerListener)
        networkJob = main.launch {
            network.status.collect { status ->
                collector?.network(status.transport.name)
                dispatch(if (status.isOnline) PlaybackEvent.NetworkAvailable else PlaybackEvent.NetworkLost)
                applyNetworkPolicy()
            }
        }
        tickerJob = main.launch {
            while (isActive) {
                delay(1_000)
                tick()
            }
        }
    }

    fun detach() {
        persistProgress(force = true)
        endSession(EndReason.USER_EXIT)
        player?.removeListener(playerListener)
        tickerJob?.cancel()
        networkJob?.cancel()
        retryJob?.cancel()
        player = null
        dispatch(PlaybackEvent.Released)
        // Forget the session: a later bind must not think this content is still loaded (found on-device).
        _state.value = SessionSideState(phase = PlaybackPhase.Released)
    }

    // ---------------------------------------------------------------- resolution (session callback)

    /** Resolves a content id into a fully configured MediaItem. Never trusts URIs from controllers (D1). */
    suspend fun resolve(contentId: String, forceRefresh: Boolean = false): MediaItem? {
        val cached = resolved[contentId]
        if (!forceRefresh && cached != null && clock.nowEpochMs() - cached.atMs < RESOLVE_TTL_MS) return cached.item
        val profile = profiles.activeProfile.first() ?: return null
        currentProfile = profile
        return when (val r = playbackRepository.resolve(contentId, profile.id)) {
            is DataResult.Success -> {
                val spec = r.value
                val offline = offlineLicenses.orElse(null)
                val download = offline?.completedDownload(contentId)
                val keySetId = if (download != null && spec.drm.scheme == DrmScheme.WIDEVINE) offline.keySetIdFor(contentId) else null
                // A completed download plays only its own renditions from the cache (online or offline);
                // otherwise ABR could pick a quality that was never downloaded (found on-device).
                val item = itemFactory.create(spec, keySetId).let { base ->
                    if (download == null) base else base.buildUpon().setStreamKeys(download.streamKeys).setCustomCacheKey(download.customCacheKey).build()
                }
                resolved[contentId] = Resolved(spec, item, clock.nowEpochMs())
                while (resolved.size > 12) resolved.remove(resolved.keys.first())
                item
            }

            is DataResult.Failure -> {
                val info = PlaybackErrorInfo(
                    category = if (r.error is DomainError.Forbidden || r.error == DomainError.NotFound) PlaybackErrorCategory.ENTITLEMENT else PlaybackErrorCategory.NETWORK,
                    code = 0,
                    message = when (r.error) {
                        is DomainError.Forbidden -> "This title isn't available on this profile."
                        DomainError.Offline -> "You're offline and this title isn't downloaded."
                        else -> "We couldn't start playback. Try again."
                    },
                    retryable = r.error.retryable,
                )
                _state.update { it.copy(contentId = contentId, phase = PlaybackPhase.Failed(info)) }
                null
            }
        }
    }

    /** Called when the session is about to set new items: starts a QoE session and the state machine. */
    suspend fun beginSession(contentId: String, requestedStartMs: Long): Long {
        endSession(EndReason.REPLACED)
        val spec = resolved[contentId]?.spec
        val profile = currentProfile ?: profiles.activeProfile.first()
        val start = if (requestedStartMs != C.TIME_UNSET) {
            requestedStartMs
        } else {
            profile?.let { p ->
                progressRepository.progress(p.id, contentId).first()?.takeIf { !it.completed }?.positionMs
            } ?: 0L
        }
        lastKnownPositionMs = start
        offlineLicenses.ifPresent { it.onPlaybackStarted(contentId) }
        val status = network.status.value
        val qoeContext = QoeSessionContext(
            sessionId = UUID.randomUUID().toString(),
            contentId = contentId,
            streamLabel = spec?.streamLabel ?: "unknown",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            osApi = Build.VERSION.SDK_INT,
            isEmulator = deviceInfo.isEmulator,
            buildType = if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) "debug" else "release",
            networkAtStart = status.transport.name,
            faultInjectionActive = faultInjectionActive(),
            drmScheme = spec?.drm?.scheme?.name ?: "NONE",
            startedAtEpochMs = clock.nowEpochMs(),
        )
        collector = QoeCollector(qoeContext, qoeRepository, appScope).also { c ->
            player?.addAnalyticsListener(c)
            c.start(contentId)
            pendingPreloadHit?.let { c.preloadHit(it) }
        }
        pendingPreloadHit = null
        _state.update { SessionSideState(contentId = contentId, spec = spec, stats = StatsForNerds(streamLabel = spec?.streamLabel)) }
        dispatch(PlaybackEvent.LoadRequested(contentId))
        dispatch(PlaybackEvent.ControllerConnected)
        applyProfilePreferences(profile)
        applyNetworkPolicy()
        return start
    }

    fun onSourceChosen(mediaId: String, preloaded: Boolean) {
        Timber.d("Source for $mediaId preloaded=$preloaded")
        pendingPreloadHit = preloaded
        collector?.preloadHit(preloaded)
    }

    fun retryFromUser() = dispatch(PlaybackEvent.RetryRequested)

    // ---------------------------------------------------------------- state machine
    private fun dispatch(event: PlaybackEvent) {
        val t = machine.reduce(machineState, event)
        machineState = t.state
        _state.update { it.copy(phase = t.state.phase) }
        t.effects.forEach(::execute)
    }

    private fun execute(effect: PlaybackEffect) {
        when (effect) {
            is PlaybackEffect.ScheduleRetry -> {
                retryJob?.cancel()
                retryJob = main.launch {
                    delay(effect.delayMs)
                    dispatch(PlaybackEvent.RetryTimerFired)
                }
            }

            PlaybackEffect.CancelRetry -> retryJob?.cancel()

            is PlaybackEffect.ReportRecovery -> collector?.recovery(effect.category.name, effect.attempt)

            is PlaybackEffect.ReportFatal -> Timber.w("Playback failed permanently: ${effect.error.category} (${effect.error.code})")

            is PlaybackEffect.Reprepare -> reprepare(effect)
        }
    }

    private fun reprepare(effect: PlaybackEffect.Reprepare) {
        val exo = player ?: return
        val contentId = _state.value.contentId ?: return
        if (effect.capResolution) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setMaxVideoSize(960, 540).build()
        }
        if (effect.refreshPlaybackUrl) {
            main.launch {
                val item = resolve(contentId, forceRefresh = true) ?: return@launch
                exo.setMediaSource(components.mediaSourceFactory.createMediaSource(item), lastKnownPositionMs)
                exo.prepare()
                exo.playWhenReady = true
            }
        } else {
            exo.seekTo(lastKnownPositionMs)
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val exo = player ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> dispatch(PlaybackEvent.PlayerBuffering)

                Player.STATE_READY -> dispatch(PlaybackEvent.PlayerReady(exo.playWhenReady))

                Player.STATE_ENDED -> {
                    dispatch(PlaybackEvent.PlayerEnded)
                    persistProgress(force = true, completed = true)
                    endSession(EndReason.COMPLETED)
                }

                else -> Unit
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (player?.playbackState == Player.STATE_READY) dispatch(PlaybackEvent.PlayerReady(playWhenReady))
            if (!playWhenReady) persistProgress(force = true)
        }

        override fun onRenderedFirstFrame() = dispatch(PlaybackEvent.FirstFrameRendered)

        override fun onPlayerError(error: PlaybackException) {
            val info = PlaybackErrorMapper.map(error)
            Timber.w("Playback error ${error.errorCodeName} → ${info.category}")
            dispatch(PlaybackEvent.PlayerError(info))
            collector?.error(info.category.name, error.errorCode, fatal = _state.value.phase is PlaybackPhase.Failed, message = error.errorCodeName)
        }
    }

    // ---------------------------------------------------------------- periodic work
    private fun tick() {
        val exo = player ?: return
        if (exo.playbackState != Player.STATE_IDLE) lastKnownPositionMs = exo.currentPosition
        persistProgress(force = false)
        collector?.flush()
        val f = exo.videoFormat
        val counters = exo.videoDecoderCounters
        counters?.ensureUpdated()
        val drm = deviceInfo.takeIf { _state.value.spec?.drm?.scheme == DrmScheme.WIDEVINE }?.drmCapabilities()
        _state.update { s ->
            s.copy(
                stats = s.stats.copy(
                    videoFormat = f?.let { listOfNotNull(it.sampleMimeType, it.codecs).joinToString(" · ") },
                    resolution = f?.let { "${it.width}×${it.height}" },
                    videoBitrate = f?.bitrate?.takeIf { it > 0 },
                    bandwidthEstimate = components.bandwidthMeter.bitrateEstimate,
                    bufferedAheadMs = exo.totalBufferedDuration,
                    droppedFrames = counters?.droppedBufferCount ?: 0,
                    decoderName = collector?.decoderName,
                    drm = s.spec?.drm?.scheme?.let { scheme ->
                        if (scheme == DrmScheme.WIDEVINE) "Widevine ${drm?.widevineSecurityLevel ?: "?"}" else scheme.name
                    },
                    ttffMs = collector?.ttffMs,
                    networkType = network.status.value.let { if (it.isOnline) it.transport.name else "OFFLINE" },
                ),
            )
        }
    }

    private fun persistProgress(force: Boolean, completed: Boolean = false) {
        val exo = player ?: return
        val spec = _state.value.spec ?: return
        val profile = currentProfile ?: return
        val now = clock.nowEpochMs()
        if (!force && (!exo.isPlaying || now - lastSavedAt < SAVE_INTERVAL_MS)) return
        val duration = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        val position = if (completed) duration else exo.currentPosition.coerceAtLeast(0)
        lastSavedAt = now
        val progress = PlaybackProgress(
            contentId = spec.contentId,
            titleId = spec.titleId,
            positionMs = position,
            durationMs = duration,
            completed = completed || position >= duration * 0.95,
            updatedAtEpochMs = now,
        )
        appScope.launch { progressRepository.saveProgress(profile.id, progress) }
    }

    private fun endSession(reason: EndReason) {
        collector?.let { c ->
            c.end(reason, player)
            player?.removeAnalyticsListener(c)
        }
        collector = null
    }

    // ---------------------------------------------------------------- policies
    private fun applyProfilePreferences(profile: Profile?) {
        val exo = player ?: return
        val prefs = profile?.preferences ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(prefs.audioLanguage)
            .setPreferredTextLanguage(prefs.subtitleLanguage)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !prefs.subtitlesEnabled)
            .clearOverrides()
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .build()
    }

    /** Cellular + data saver caps video bitrate (spec §9); Wi-Fi removes the cap. */
    private fun applyNetworkPolicy() {
        val exo = player ?: return
        val status = network.status.value
        val saver = currentProfile?.preferences?.cellularDataSaver ?: true
        val cap = if (status.transport == NetworkTransport.CELLULAR && saver) CELLULAR_MAX_BITRATE else Int.MAX_VALUE
        if (exo.trackSelectionParameters.maxVideoBitrate != cap) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setMaxVideoBitrate(cap).build()
        }
    }

    private fun faultInjectionActive(): Boolean = devControls.orElse(null)?.let {
        it.mediaFaults.value != MediaFaultConfig() || it.backendFaults.value.copy(latencyMs = 250, latencyJitterMs = 250) != BackendFaultConfig()
    } ?: false

    companion object {
        const val RESOLVE_TTL_MS = 2 * 60_000L
        const val SAVE_INTERVAL_MS = 10_000L
        const val CELLULAR_MAX_BITRATE = 1_500_000
    }
}

/** Offline Widevine licences are owned by the downloads module; playback only needs the key set id. */
interface OfflineLicenseLookup {
    fun keySetIdFor(contentId: String): ByteArray?

    /** Completed download for this content, if any. Playback is restricted to its stream keys. */
    suspend fun completedDownload(contentId: String): androidx.media3.exoplayer.offline.DownloadRequest?

    /** Starts the 48-hour playback window on first offline play (FR-DL-4). */
    fun onPlaybackStarted(contentId: String)
}
