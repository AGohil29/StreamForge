package dev.streamforge.core.playback.media3

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds the preload manager and players from ONE DefaultPreloadManager.Builder so they share
 * LoadControl, BandwidthMeter, renderers and playback looper — a hard requirement for handing a
 * preloaded source to a player (D1). buildExoPlayer() may be called again after a service restart.
 */
@UnstableApi
@Singleton
class PlaybackComponents @Inject constructor(
    @ApplicationContext private val context: Context,
    infrastructure: MediaInfrastructure,
) {
    val bandwidthMeter: DefaultBandwidthMeter = DefaultBandwidthMeter.getSingletonInstance(context)

    /** Long-form VOD buffering (spec §9). Values are tuning inputs, re-evaluated with benchmark data. */
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(30_000, 60_000, 1_500, 3_000)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val mediaSourceFactory: MediaSource.Factory = infrastructure.mediaSourceFactory

    /** Rank 0 = most likely next play (hero / next episode): buffer 5 s. Rank 1: tracks selected. Others: prepared. */
    private val targetStatus = TargetPreloadStatusControl<Int, PreloadStatus> { rank ->
        when (rank) {
            0 -> PreloadStatus.specifiedRangeLoaded(5_000L)
            1 -> PreloadStatus.PRELOAD_STATUS_TRACKS_SELECTED
            else -> PreloadStatus.PRELOAD_STATUS_SOURCE_PREPARED
        }
    }

    private val builder = DefaultPreloadManager.Builder(context, targetStatus)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(loadControl)
        .setBandwidthMeter(bandwidthMeter)
        .setRenderersFactory(DefaultRenderersFactory(context).setEnableDecoderFallback(true))

    val preloadManager: DefaultPreloadManager by lazy { builder.build() }

    fun newPlayer(): ExoPlayer {
        preloadManager // the manager must exist before players are built from the same builder
        return builder.buildExoPlayer(
            ExoPlayer.Builder(context)
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                    /* handleAudioFocus= */
                    true,
                )
                .setHandleAudioBecomingNoisy(true)
                .setSeekBackIncrementMs(10_000)
                .setSeekForwardIncrementMs(10_000),
        )
    }
}

/**
 * The player the MediaSession sees. A MediaController can only send MediaItems, so this wrapper turns
 * setMediaItem(s) into setMediaSource(s), using a preloaded source when the preload manager has one.
 */
@UnstableApi
class PreloadAwarePlayer(
    private val exo: ExoPlayer,
    private val preloadManager: DefaultPreloadManager,
    private val factory: MediaSource.Factory,
    private val onSourceChosen: (mediaId: String, preloaded: Boolean) -> Unit,
) : ForwardingPlayer(exo) {

    private fun sourceFor(item: MediaItem): MediaSource {
        val preloaded = preloadManager.getMediaSource(item)
        onSourceChosen(item.mediaId, preloaded != null)
        return preloaded ?: factory.createMediaSource(item)
    }

    override fun setMediaItem(mediaItem: MediaItem) = exo.setMediaSource(sourceFor(mediaItem))
    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) = exo.setMediaSource(sourceFor(mediaItem), startPositionMs)
    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) = exo.setMediaSource(sourceFor(mediaItem), resetPosition)
    override fun setMediaItems(mediaItems: MutableList<MediaItem>) = exo.setMediaSources(mediaItems.map(::sourceFor))
    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) = exo.setMediaSources(mediaItems.map(::sourceFor), resetPosition)
    override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) = exo.setMediaSources(mediaItems.map(::sourceFor), startIndex, startPositionMs)
}
