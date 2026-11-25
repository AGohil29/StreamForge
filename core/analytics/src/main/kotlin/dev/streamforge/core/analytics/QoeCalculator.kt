package dev.streamforge.core.analytics

import kotlinx.serialization.Serializable

@Serializable
data class QoeSummary(
    /** Play request → first rendered frame. Null if the first frame never rendered. */
    val ttffMs: Long?,
    val startupPhases: Map<String, Long>,
    /** Exit Before Video Start: user left before first frame without a fatal error. */
    val exitedBeforeStart: Boolean,
    /** Video Start Failure: fatal error before first frame. */
    val startFailure: Boolean,
    /** Video Playback Failure: fatal error after first frame. */
    val playbackFailure: Boolean,
    val rebufferCount: Int,
    val rebufferDurationMs: Long,
    val seekBufferDurationMs: Long,
    val playingTimeMs: Long,
    val rebufferRatio: Double,
    val rebuffersPerMinute: Double,
    /** Bitrate weighted by the time each rendition was actually playing (bps). */
    val timeWeightedBitrate: Long?,
    val upSwitches: Int,
    val downSwitches: Int,
    val droppedFrames: Int,
    val renderedFrames: Int,
    val droppedFrameRatio: Double,
    val errorCount: Int,
    val recoveryAttempts: Int,
    val networkChanges: Int,
    val completed: Boolean,
    val endReason: EndReason?,
    val maxHeight: Int?,
)

/**
 * Pure fold over an ordered event list. Definitions are documented in docs/PLAYBACK_ENGINE.md (QoE)
 * and mirror industry conventions (EBVS/VSF/VPF, rebuffer ratio). Seek-induced buffering is
 * excluded from rebuffering and reported separately.
 */
object QoeCalculator {

    fun summarize(events: List<QoeEvent>): QoeSummary {
        val sorted = events.sortedBy { it.atMs }
        val endAt = sorted.lastOrNull()?.atMs ?: 0L

        var requestAt: Long? = null
        var firstFrameAt: Long? = null
        val phases = linkedMapOf<String, Long>()

        var bufferingSince: Long? = null
        var bufferingCause: BufferingCause? = null
        var rebufferCount = 0
        var rebufferMs = 0L
        var seekBufferMs = 0L

        var playingSince: Long? = null
        var playingMs = 0L

        var currentBitrate: Int? = null
        var currentHeight: Int? = null
        var maxHeight: Int? = null
        var bitrateTimeProduct = 0.0
        var bitrateWeightMs = 0L
        var up = 0
        var down = 0

        var rendered = 0
        var dropped = 0
        var errors = 0
        var fatalBeforeStart = false
        var fatalAfterStart = false
        var recoveries = 0
        var networkChanges = 0
        var completed = false
        var endReason: EndReason? = null

        fun closePlaying(at: Long) {
            val since = playingSince ?: return
            val delta = (at - since).coerceAtLeast(0)
            playingMs += delta
            currentBitrate?.let {
                bitrateTimeProduct += it.toDouble() * delta
                bitrateWeightMs += delta
            }
            playingSince = at
        }

        fun closeBuffering(at: Long) {
            val since = bufferingSince ?: return
            val delta = (at - since).coerceAtLeast(0)
            when (bufferingCause) {
                BufferingCause.REBUFFER -> rebufferMs += delta
                BufferingCause.SEEK -> seekBufferMs += delta
                else -> Unit
            }
            bufferingSince = null
            bufferingCause = null
        }

        for (e in sorted) {
            when (e) {
                is QoeEvent.PlayRequested -> if (requestAt == null) requestAt = e.atMs

                is QoeEvent.StartupPhase -> phases[e.phase] = e.durationMs

                is QoeEvent.FirstFrameRendered -> if (firstFrameAt == null) firstFrameAt = e.atMs

                is QoeEvent.BufferingStarted -> {
                    closeBuffering(e.atMs)
                    // Buffering before the first frame is startup, never a rebuffer.
                    val cause = if (firstFrameAt == null) BufferingCause.INITIAL else e.cause
                    if (cause == BufferingCause.REBUFFER) rebufferCount++
                    bufferingSince = e.atMs
                    bufferingCause = cause
                }

                is QoeEvent.BufferingEnded -> closeBuffering(e.atMs)

                is QoeEvent.PlayingChanged -> {
                    if (e.isPlaying) {
                        if (playingSince == null) playingSince = e.atMs
                    } else {
                        closePlaying(e.atMs)
                        playingSince = null
                    }
                }

                is QoeEvent.Seek -> Unit

                is QoeEvent.VideoFormatChanged -> {
                    closePlaying(e.atMs)
                    currentHeight?.let { prev ->
                        if (e.height > prev) {
                            up++
                        } else if (e.height < prev) {
                            down++
                        }
                    }
                    currentBitrate = e.bitrate.takeIf { it > 0 }
                    currentHeight = e.height
                    maxHeight = maxOf(maxHeight ?: 0, e.height)
                }

                is QoeEvent.BandwidthEstimate -> Unit

                is QoeEvent.FrameCounters -> {
                    rendered = e.rendered
                    dropped = e.dropped
                }

                is QoeEvent.Error -> {
                    errors++
                    if (e.fatal) {
                        if (firstFrameAt == null) fatalBeforeStart = true else fatalAfterStart = true
                    }
                }

                is QoeEvent.RecoveryAttempt -> recoveries++

                is QoeEvent.NetworkChanged -> networkChanges++

                is QoeEvent.Completed -> completed = true

                is QoeEvent.SessionEnded -> {
                    closePlaying(e.atMs)
                    playingSince = null
                    closeBuffering(e.atMs)
                    endReason = e.reason
                }
            }
        }
        // Session still open: account intervals up to the last event.
        closePlaying(endAt)
        closeBuffering(endAt)

        val ttff = if (requestAt != null && firstFrameAt != null) firstFrameAt!! - requestAt!! else null
        val playingMinutes = playingMs / 60_000.0
        val denominator = playingMs + rebufferMs
        return QoeSummary(
            ttffMs = ttff,
            startupPhases = phases,
            exitedBeforeStart = firstFrameAt == null && !fatalBeforeStart && endReason != null,
            startFailure = fatalBeforeStart,
            playbackFailure = fatalAfterStart,
            rebufferCount = rebufferCount,
            rebufferDurationMs = rebufferMs,
            seekBufferDurationMs = seekBufferMs,
            playingTimeMs = playingMs,
            rebufferRatio = if (denominator == 0L) 0.0 else rebufferMs.toDouble() / denominator,
            rebuffersPerMinute = if (playingMinutes <= 0.0) 0.0 else rebufferCount / playingMinutes,
            timeWeightedBitrate = if (bitrateWeightMs == 0L) null else (bitrateTimeProduct / bitrateWeightMs).toLong(),
            upSwitches = up,
            downSwitches = down,
            droppedFrames = dropped,
            renderedFrames = rendered,
            droppedFrameRatio = if (rendered + dropped == 0) 0.0 else dropped.toDouble() / (rendered + dropped),
            errorCount = errors,
            recoveryAttempts = recoveries,
            networkChanges = networkChanges,
            completed = completed || endReason == EndReason.COMPLETED,
            endReason = endReason,
            maxHeight = maxHeight,
        )
    }
}

/** Cross-session aggregation for the developer dashboard. */
data class QoeAggregate(
    val sessions: Int,
    val ttffP50Ms: Long?,
    val ttffP90Ms: Long?,
    val ebvsRate: Double,
    val startFailureRate: Double,
    val playbackFailureRate: Double,
    val meanRebufferRatio: Double,
    val meanBitrate: Long?,
) {
    companion object {
        fun of(summaries: List<QoeSummary>): QoeAggregate {
            val n = summaries.size
            val ttffs = summaries.mapNotNull { it.ttffMs }.sorted()
            val bitrates = summaries.mapNotNull { it.timeWeightedBitrate }
            fun rate(p: (QoeSummary) -> Boolean) = if (n == 0) 0.0 else summaries.count(p).toDouble() / n
            return QoeAggregate(
                sessions = n,
                ttffP50Ms = percentile(ttffs, 0.50),
                ttffP90Ms = percentile(ttffs, 0.90),
                ebvsRate = rate { it.exitedBeforeStart },
                startFailureRate = rate { it.startFailure },
                playbackFailureRate = rate { it.playbackFailure },
                meanRebufferRatio = summaries.filter { it.ttffMs != null }.map { it.rebufferRatio }.average().takeIf { !it.isNaN() } ?: 0.0,
                meanBitrate = if (bitrates.isEmpty()) null else bitrates.average().toLong(),
            )
        }

        /** Nearest-rank percentile on a sorted list. */
        fun percentile(sorted: List<Long>, p: Double): Long? {
            if (sorted.isEmpty()) return null
            val rank = kotlin.math.ceil(p * sorted.size).toInt().coerceIn(1, sorted.size)
            return sorted[rank - 1]
        }
    }
}
