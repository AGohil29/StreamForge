package dev.streamforge.core.analytics

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.analytics.QoeEvent.BufferingEnded
import dev.streamforge.core.analytics.QoeEvent.BufferingStarted
import dev.streamforge.core.analytics.QoeEvent.FirstFrameRendered
import dev.streamforge.core.analytics.QoeEvent.PlayRequested
import dev.streamforge.core.analytics.QoeEvent.PlayingChanged
import dev.streamforge.core.analytics.QoeEvent.SessionEnded
import dev.streamforge.core.analytics.QoeEvent.VideoFormatChanged
import org.junit.jupiter.api.Test

/** Hand-computed fixtures: every expected number below can be verified with pen and paper. */
class QoeCalculatorTest {

    @Test
    fun `ttff, rebuffer ratio and time-weighted bitrate`() {
        val events = listOf(
            PlayRequested(1_000, "c1"),
            BufferingStarted(1_000, BufferingCause.INITIAL),
            VideoFormatChanged(1_400, bitrate = 1_000_000, width = 640, height = 360),
            FirstFrameRendered(1_800),
            BufferingEnded(1_800),
            PlayingChanged(1_800, isPlaying = true),
            // 10 s at 1 Mbps
            VideoFormatChanged(11_800, bitrate = 3_000_000, width = 1280, height = 720),
            // 10 s at 3 Mbps, then a 2 s rebuffer
            PlayingChanged(21_800, isPlaying = false),
            BufferingStarted(21_800, BufferingCause.REBUFFER),
            BufferingEnded(23_800),
            PlayingChanged(23_800, isPlaying = true),
            // 20 s more at 3 Mbps
            SessionEnded(43_800, EndReason.USER_EXIT),
        )

        val s = QoeCalculator.summarize(events)

        assertThat(s.ttffMs).isEqualTo(800)
        assertThat(s.playingTimeMs).isEqualTo(40_000)
        assertThat(s.rebufferCount).isEqualTo(1)
        assertThat(s.rebufferDurationMs).isEqualTo(2_000)
        // 2 / (40 + 2)
        assertThat(s.rebufferRatio).isWithin(1e-9).of(2.0 / 42.0)
        // (10*1M + 30*3M) / 40 = 2.5 Mbps
        assertThat(s.timeWeightedBitrate).isEqualTo(2_500_000)
        assertThat(s.upSwitches).isEqualTo(1)
        assertThat(s.downSwitches).isEqualTo(0)
        assertThat(s.exitedBeforeStart).isFalse()
        assertThat(s.rebuffersPerMinute).isWithin(1e-9).of(1.5)
    }

    @Test
    fun `buffering before first frame is never a rebuffer and seek buffering is separate`() {
        val events = listOf(
            PlayRequested(0, "c1"),
            BufferingStarted(0, BufferingCause.REBUFFER), // mislabelled by producer; must be startup
            FirstFrameRendered(500),
            BufferingEnded(500),
            PlayingChanged(500, true),
            BufferingStarted(5_500, BufferingCause.SEEK),
            BufferingEnded(6_500),
            SessionEnded(10_500, EndReason.USER_EXIT),
        )
        val s = QoeCalculator.summarize(events)
        assertThat(s.rebufferCount).isEqualTo(0)
        assertThat(s.rebufferDurationMs).isEqualTo(0)
        assertThat(s.seekBufferDurationMs).isEqualTo(1_000)
    }

    @Test
    fun `exit before video start vs start failure`() {
        val ebvs = QoeCalculator.summarize(
            listOf(PlayRequested(0, "c"), BufferingStarted(0, BufferingCause.INITIAL), SessionEnded(3_000, EndReason.USER_EXIT)),
        )
        assertThat(ebvs.exitedBeforeStart).isTrue()
        assertThat(ebvs.startFailure).isFalse()
        assertThat(ebvs.ttffMs).isNull()

        val vsf = QoeCalculator.summarize(
            listOf(
                PlayRequested(0, "c"),
                QoeEvent.Error(2_000, "network", 2001, fatal = true, message = null),
                SessionEnded(2_100, EndReason.ERROR),
            ),
        )
        assertThat(vsf.startFailure).isTrue()
        assertThat(vsf.exitedBeforeStart).isFalse()
    }

    @Test
    fun `nearest-rank percentiles`() {
        val sorted = listOf(100L, 200L, 300L, 400L, 500L, 600L, 700L, 800L, 900L, 1000L)
        assertThat(QoeAggregate.percentile(sorted, 0.5)).isEqualTo(500)
        assertThat(QoeAggregate.percentile(sorted, 0.9)).isEqualTo(900)
        assertThat(QoeAggregate.percentile(emptyList(), 0.9)).isNull()
    }
}
