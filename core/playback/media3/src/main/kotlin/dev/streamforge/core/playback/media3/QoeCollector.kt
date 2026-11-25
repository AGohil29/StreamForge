package dev.streamforge.core.playback.media3

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import dev.streamforge.core.analytics.BufferingCause
import dev.streamforge.core.analytics.EndReason
import dev.streamforge.core.analytics.QoeEvent
import dev.streamforge.core.analytics.QoeRepository
import dev.streamforge.core.analytics.QoeSessionContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Translates Media3 analytics callbacks into QoE events with monotonic timestamps. One instance per
 * playback session. Events are buffered and flushed to the repository off the main thread.
 */
@UnstableApi
class QoeCollector(
    private val context: QoeSessionContext,
    private val repository: QoeRepository,
    private val ioScope: CoroutineScope,
) : AnalyticsListener {

    private val pending = mutableListOf<QoeEvent>()
    private var firstFrameAt: Long? = null
    private var requestAt: Long = 0
    private var seekPending = false
    private var lastBandwidthAt = 0L
    private var manifestRecorded = false
    private var drmAcquiredAt: Long? = null
    var decoderName: String? = null
        private set
    var ended = false
        private set

    val sessionId: String get() = context.sessionId
    val ttffMs: Long? get() = firstFrameAt?.let { it - requestAt }

    private fun now() = SystemClock.elapsedRealtime()

    private fun emit(e: QoeEvent) {
        if (!ended) pending += e
    }

    fun start(contentId: String) {
        requestAt = now()
        ioScope.launch { repository.startSession(context) }
        emit(QoeEvent.PlayRequested(requestAt, contentId))
    }

    fun preloadHit(hit: Boolean) = emit(QoeEvent.StartupPhase(now(), "preloaded_source", if (hit) 1 else 0))
    fun recovery(cause: String, attempt: Int) = emit(QoeEvent.RecoveryAttempt(now(), cause, attempt))
    fun network(transport: String) = emit(QoeEvent.NetworkChanged(now(), transport))

    /** Fatality is decided by the state machine (recovery policy), not by the raw exception. */
    fun error(category: String, code: Int, fatal: Boolean, message: String?) = emit(QoeEvent.Error(now(), category, code, fatal, message))

    fun flush() {
        if (pending.isEmpty()) return
        val batch = pending.toList()
        pending.clear()
        ioScope.launch { repository.appendEvents(context.sessionId, batch) }
    }

    fun end(reason: EndReason, player: ExoPlayer?) {
        if (ended) return
        player?.videoDecoderCounters?.let { c ->
            c.ensureUpdated()
            emit(QoeEvent.FrameCounters(now(), c.renderedOutputBufferCount, c.droppedBufferCount))
        }
        emit(QoeEvent.SessionEnded(now(), reason))
        ended = true
        val batch = pending.toList()
        pending.clear()
        ioScope.launch {
            repository.appendEvents(context.sessionId, batch)
            repository.endSession(context.sessionId)
        }
    }

    // ---- AnalyticsListener ----
    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        when (state) {
            Player.STATE_BUFFERING -> {
                val cause = when {
                    firstFrameAt == null -> BufferingCause.INITIAL
                    seekPending -> BufferingCause.SEEK
                    else -> BufferingCause.REBUFFER
                }
                emit(QoeEvent.BufferingStarted(now(), cause))
            }
            Player.STATE_READY -> {
                emit(QoeEvent.BufferingEnded(now()))
                seekPending = false
            }
            Player.STATE_ENDED -> emit(QoeEvent.Completed(now()))
            else -> Unit
        }
    }

    override fun onIsPlayingChanged(eventTime: AnalyticsListener.EventTime, isPlaying: Boolean) =
        emit(QoeEvent.PlayingChanged(now(), isPlaying))

    override fun onPositionDiscontinuity(eventTime: AnalyticsListener.EventTime, oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            seekPending = true
            emit(QoeEvent.Seek(now(), oldPosition.positionMs, newPosition.positionMs))
        }
    }

    override fun onRenderedFirstFrame(eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
        if (firstFrameAt == null) {
            firstFrameAt = now()
            emit(QoeEvent.FirstFrameRendered(firstFrameAt!!))
        }
    }

    override fun onVideoInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
        emit(QoeEvent.VideoFormatChanged(now(), if (format.bitrate == Format.NO_VALUE) 0 else format.bitrate, format.width, format.height))
    }

    override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
        this.decoderName = decoderName
        emit(QoeEvent.StartupPhase(now(), "decoder_init", initializationDurationMs))
    }

    override fun onBandwidthEstimate(eventTime: AnalyticsListener.EventTime, totalLoadTimeMs: Int, totalBytesLoaded: Long, bitrateEstimate: Long) {
        val t = now()
        if (t - lastBandwidthAt >= 5_000) {
            lastBandwidthAt = t
            emit(QoeEvent.BandwidthEstimate(t, bitrateEstimate))
        }
    }

    override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData) {
        if (!manifestRecorded && mediaLoadData.dataType == C.DATA_TYPE_MANIFEST) {
            manifestRecorded = true
            emit(QoeEvent.StartupPhase(now(), "manifest", loadEventInfo.loadDurationMs))
        }
    }

    override fun onDrmSessionAcquired(eventTime: AnalyticsListener.EventTime, state: Int) {
        if (drmAcquiredAt == null) drmAcquiredAt = now()
    }

    override fun onDrmKeysLoaded(eventTime: AnalyticsListener.EventTime) {
        drmAcquiredAt?.let { emit(QoeEvent.StartupPhase(now(), "drm_license", now() - it)) }
    }

}
