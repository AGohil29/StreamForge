package dev.streamforge.core.playback.media3

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.streamforge.core.playback.PlaybackEngine
import dev.streamforge.core.playback.PlaybackSnapshot
import dev.streamforge.core.playback.TrackOption
import dev.streamforge.core.playback.VideoQualityOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Values that only the controller knows (positions, tracks); merged with service-side state. */
private data class ControllerState(
    val positionMs: Long = 0,
    val bufferedMs: Long = 0,
    val durationMs: Long = 0,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val speed: Float = 1f,
    val qualities: List<VideoQualityOption> = emptyList(),
    val selectedQuality: VideoQualityOption? = null,
    val audio: List<TrackOption> = emptyList(),
    val selectedAudio: TrackOption? = null,
    val text: List<TrackOption> = emptyList(),
    val selectedText: TrackOption? = null,
)

/**
 * UI-side engine. Commands go through a MediaController so our UI behaves exactly like any other
 * controller (notification, Bluetooth, Assistant). Rich telemetry (state machine phase, stats) is
 * read in-process from the coordinator — the controller protocol has no channel for it.
 */
@UnstableApi
@Singleton
class MediaControllerPlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val coordinator: PlaybackCoordinator,
) : PlaybackEngine {

    private val scope = MainScope()
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var ticker: Job? = null
    private val controllerState = MutableStateFlow(ControllerState())
    private val _surfacePlayer = MutableStateFlow<Player?>(null)
    override val surfacePlayer: StateFlow<Player?> = _surfacePlayer

    override val snapshot: StateFlow<PlaybackSnapshot> = combine(coordinator.state, controllerState) { s, c ->
        PlaybackSnapshot(
            phase = s.phase,
            contentId = s.contentId,
            title = s.spec?.title.orEmpty(),
            subtitle = s.spec?.subtitle,
            positionMs = c.positionMs,
            bufferedPositionMs = c.bufferedMs,
            durationMs = c.durationMs,
            isPlaying = c.isPlaying,
            playWhenReady = c.playWhenReady,
            speed = c.speed,
            videoQualities = c.qualities,
            selectedQuality = c.selectedQuality,
            audioTracks = c.audio,
            selectedAudio = c.selectedAudio,
            subtitleTracks = c.text,
            selectedSubtitle = c.selectedText,
            markers = s.spec?.markers ?: dev.streamforge.core.model.PlaybackMarkers(),
            nextContentId = s.spec?.nextContentId,
            isDrmProtected = s.spec?.drm?.scheme != null && s.spec.drm.scheme != dev.streamforge.core.model.DrmScheme.NONE,
            stats = s.stats,
        )
    }.stateIn(scope, SharingStarted.Eagerly, PlaybackSnapshot())

    override suspend fun connect() {
        timber.log.Timber.d("engine.connect controller=${controller != null}")
        if (controller != null) return
        val f = future ?: MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
            .buildAsync()
            .also { future = it }
        val c = f.await()
        controller = c
        c.addListener(listener)
        _surfacePlayer.value = c
        refreshTracks(c.currentTracks, c)
        ticker = scope.launch {
            while (isActive) {
                updatePositions(c)
                delay(500)
            }
        }
    }

    override fun disconnect() {
        timber.log.Timber.d("engine.disconnect")
        ticker?.cancel()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        _surfacePlayer.value = null
    }

    override fun load(contentId: String, startPositionMs: Long?, playWhenReady: Boolean) {
        val c = controller ?: return
        c.setMediaItem(MediaItem.Builder().setMediaId(contentId).build(), startPositionMs ?: C.TIME_UNSET)
        c.prepare()
        c.playWhenReady = playWhenReady
    }

    override fun play() {
        controller?.play()
    }
    override fun pause() {
        controller?.pause()
    }
    override fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0))
    }
    override fun seekBy(deltaMs: Long) {
        controller?.let { it.seekTo((it.currentPosition + deltaMs).coerceIn(0, maxOf(0, it.duration))) }
    }
    override fun setSpeed(speed: Float) {
        controller?.playbackParameters = PlaybackParameters(speed)
    }

    override fun selectVideoQuality(option: VideoQualityOption?) = updateParams { c, b ->
        if (option == null) {
            b.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            c.currentTracks.groups.getOrNull(option.groupIndex)?.let { g -> b.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, option.trackIndex)) }
        }
    }

    override fun selectAudioTrack(option: TrackOption) = updateParams { c, b ->
        c.currentTracks.groups.getOrNull(option.groupIndex)?.let { g -> b.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, option.trackIndex)) }
    }

    override fun selectSubtitleTrack(option: TrackOption?) = updateParams { c, b ->
        if (option == null) {
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            c.currentTracks.groups.getOrNull(option.groupIndex)?.let { g -> b.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, option.trackIndex)) }
        }
    }

    override fun retry() {
        controller?.sendCustomCommand(SessionCommand(PlaybackService.ACTION_RETRY, Bundle.EMPTY), Bundle.EMPTY)
    }

    override fun skipToNext() {
        snapshot.value.nextContentId?.let { load(it, startPositionMs = 0) }
    }

    /** In PiP the window is tiny: cap resolution to save bandwidth and decoder power (spec §6–7). */
    override fun onPictureInPictureChanged(inPip: Boolean, windowHeightPx: Int) = updateParams { _, b ->
        if (inPip) b.setMaxVideoSize(Int.MAX_VALUE, windowHeightPx.coerceAtLeast(240)) else b.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
    }

    override fun onBackgrounded() {
        controller?.pause()
    }

    private fun updateParams(block: (MediaController, androidx.media3.common.TrackSelectionParameters.Builder) -> Unit) {
        val c = controller ?: return
        val b = c.trackSelectionParameters.buildUpon()
        block(c, b)
        c.trackSelectionParameters = b.build()
    }

    private val listener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            controller?.let { refreshTracks(tracks, it) }
        }
        override fun onEvents(player: Player, events: Player.Events) {
            controller?.let { updatePositions(it) }
        }
    }

    private fun updatePositions(c: MediaController) = controllerState.update {
        it.copy(
            positionMs = c.currentPosition.coerceAtLeast(0),
            bufferedMs = c.bufferedPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0,
            isPlaying = c.isPlaying,
            playWhenReady = c.playWhenReady,
            speed = c.playbackParameters.speed,
        )
    }

    private fun refreshTracks(tracks: Tracks, c: MediaController) {
        val qualities = mutableListOf<VideoQualityOption>()
        val audio = mutableListOf<TrackOption>()
        val text = mutableListOf<TrackOption>()
        var selAudio: TrackOption? = null
        var selText: TrackOption? = null
        tracks.groups.forEachIndexed { gi, g ->
            for (ti in 0 until g.length) {
                if (!g.isTrackSupported(ti)) continue
                val f = g.getTrackFormat(ti)
                when (g.type) {
                    C.TRACK_TYPE_VIDEO -> if (f.height > 0) qualities += VideoQualityOption(f.height, f.bitrate, gi, ti)

                    C.TRACK_TYPE_AUDIO -> TrackOption("a$gi:$ti", f.label ?: languageName(f.language) ?: "Audio ${audio.size + 1}", f.language, gi, ti)
                        .also {
                            audio += it
                            if (g.isTrackSelected(ti)) selAudio = it
                        }

                    C.TRACK_TYPE_TEXT -> TrackOption("t$gi:$ti", f.label ?: languageName(f.language) ?: "Subtitles ${text.size + 1}", f.language, gi, ti)
                        .also {
                            text += it
                            if (g.isTrackSelected(ti)) selText = it
                        }
                }
            }
        }
        val overrides = c.trackSelectionParameters.overrides
        val selectedQuality = qualities.firstOrNull { q ->
            tracks.groups.getOrNull(q.groupIndex)?.let { g -> overrides[g.mediaTrackGroup]?.trackIndices?.contains(q.trackIndex) } == true
        }
        controllerState.update {
            it.copy(
                qualities = qualities.distinctBy { q -> q.height }.sortedByDescending { q -> q.height },
                selectedQuality = selectedQuality,
                audio = audio.distinctBy { a -> a.label },
                selectedAudio = selAudio,
                text = text.distinctBy { t -> t.label },
                selectedText = selText,
            )
        }
    }

    private fun languageName(code: String?): String? = code?.takeIf { it.isNotBlank() && it != "und" }?.let { java.util.Locale.forLanguageTag(it).getDisplayName(java.util.Locale.getDefault()).replaceFirstChar { c -> c.uppercase() } }
}
