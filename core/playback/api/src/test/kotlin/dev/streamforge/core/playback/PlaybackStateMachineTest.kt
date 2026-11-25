package dev.streamforge.core.playback

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.playback.PlaybackErrorCategory.DECODER
import dev.streamforge.core.playback.PlaybackErrorCategory.NETWORK
import dev.streamforge.core.playback.PlaybackErrorCategory.PARSING
import org.junit.Test

class PlaybackStateMachineTest {

    private val machine = PlaybackStateMachine()

    private fun MachineState.on(vararg events: PlaybackEvent): Transition =
        events.fold(Transition(this)) { t, e -> machine.reduce(t.state, e) }

    private fun err(category: PlaybackErrorCategory) = PlaybackEvent.PlayerError(PlaybackErrorInfo(category, 0, "x", true))

    private val playing = MachineState().on(
        PlaybackEvent.LoadRequested("c1"),
        PlaybackEvent.ControllerConnected,
        PlaybackEvent.PlayerBuffering,
        PlaybackEvent.FirstFrameRendered,
        PlaybackEvent.PlayerReady(playWhenReady = true),
    ).state

    @Test
    fun `happy path reaches Playing and initial buffering is flagged`() {
        val buffering = MachineState().on(PlaybackEvent.LoadRequested("c1"), PlaybackEvent.ControllerConnected, PlaybackEvent.PlayerBuffering)
        assertThat(buffering.state.phase).isEqualTo(PlaybackPhase.Buffering(initial = true))
        assertThat(playing.phase).isEqualTo(PlaybackPhase.Playing)
        assertThat(playing.on(PlaybackEvent.PlayerBuffering).state.phase).isEqualTo(PlaybackPhase.Buffering(initial = false))
    }

    @Test
    fun `network error online schedules backoff retry then reprepares`() {
        val t1 = machine.reduce(playing, err(NETWORK))
        assertThat(t1.state.phase).isEqualTo(PlaybackPhase.Recovering(1, NETWORK))
        assertThat(t1.effects).contains(PlaybackEffect.ScheduleRetry(1_000))

        val t2 = machine.reduce(t1.state, PlaybackEvent.RetryTimerFired)
        assertThat(t2.effects).containsExactly(PlaybackEffect.Reprepare(false, false, false))
    }

    @Test
    fun `network error offline waits for network and recovers when it returns`() {
        val offline = machine.reduce(playing, PlaybackEvent.NetworkLost).state
        val t1 = machine.reduce(offline, err(NETWORK))
        assertThat(t1.state.phase).isEqualTo(PlaybackPhase.WaitingForNetwork)
        assertThat(t1.effects.filterIsInstance<PlaybackEffect.ScheduleRetry>()).isEmpty()

        val t2 = machine.reduce(t1.state, PlaybackEvent.NetworkAvailable)
        assertThat(t2.state.phase).isInstanceOf(PlaybackPhase.Recovering::class.java)
        assertThat(t2.effects.single()).isInstanceOf(PlaybackEffect.Reprepare::class.java)
    }

    @Test
    fun `losing network while a retry is pending moves to waiting and cancels the timer`() {
        val recovering = machine.reduce(playing, err(NETWORK)).state
        val t = machine.reduce(recovering, PlaybackEvent.NetworkLost)
        assertThat(t.state.phase).isEqualTo(PlaybackPhase.WaitingForNetwork)
        assertThat(t.effects).containsExactly(PlaybackEffect.CancelRetry)
    }

    @Test
    fun `parse errors fail immediately`() {
        val t = machine.reduce(playing, err(PARSING))
        assertThat(t.state.phase).isInstanceOf(PlaybackPhase.Failed::class.java)
        assertThat(t.effects.single()).isInstanceOf(PlaybackEffect.ReportFatal::class.java)
    }

    @Test
    fun `decoder error retries once with resolution cap and decoder fallback, then fails`() {
        val t1 = machine.reduce(playing, err(DECODER))
        val t2 = machine.reduce(t1.state, PlaybackEvent.RetryTimerFired)
        assertThat(t2.effects).containsExactly(PlaybackEffect.Reprepare(false, true, true))
        val t3 = machine.reduce(t2.state, err(DECODER))
        assertThat(t3.state.phase).isInstanceOf(PlaybackPhase.Failed::class.java)
    }

    @Test
    fun `session retry budget is bounded`() {
        var state = playing
        repeat(5) { state = machine.reduce(state, err(NETWORK)).state }
        assertThat(state.phase).isInstanceOf(PlaybackPhase.Recovering::class.java)
        assertThat(machine.reduce(state, err(NETWORK)).state.phase).isInstanceOf(PlaybackPhase.Failed::class.java)
    }

    @Test
    fun `ready after recovery resets the budget`() {
        val recovering = machine.reduce(playing, err(NETWORK)).state
        val ready = machine.reduce(recovering, PlaybackEvent.PlayerReady(true)).state
        assertThat(ready.retryAttempts).isEqualTo(0)
        assertThat(ready.phase).isEqualTo(PlaybackPhase.Playing)
    }

    @Test
    fun `manual retry from failed refreshes the url with a fresh budget`() {
        val failed = machine.reduce(playing, err(PARSING)).state
        val t = machine.reduce(failed, PlaybackEvent.RetryRequested)
        assertThat(t.effects).containsExactly(PlaybackEffect.Reprepare(true, false, false))
        assertThat(t.state.retryAttempts).isEqualTo(0)
    }

    @Test
    fun `released engine ignores events until a new load`() {
        val released = machine.reduce(playing, PlaybackEvent.Released).state
        assertThat(machine.reduce(released, PlaybackEvent.PlayerReady(true)).state.phase).isEqualTo(PlaybackPhase.Released)
        assertThat(machine.reduce(released, PlaybackEvent.LoadRequested("c2")).state.phase).isEqualTo(PlaybackPhase.Connecting)
    }

    @Test
    fun `retry timer outside recovery is ignored`() {
        assertThat(machine.reduce(playing, PlaybackEvent.RetryTimerFired).effects).isEmpty()
    }
}
