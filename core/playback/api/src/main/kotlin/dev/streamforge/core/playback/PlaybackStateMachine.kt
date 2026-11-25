package dev.streamforge.core.playback

/** High-level playback phases. Kept deliberately smaller than Media3's state x playWhenReady matrix. */
sealed interface PlaybackPhase {
    data object Idle : PlaybackPhase
    data object Connecting : PlaybackPhase
    data object Preparing : PlaybackPhase
    data class Buffering(val initial: Boolean) : PlaybackPhase
    data object Playing : PlaybackPhase
    data object Paused : PlaybackPhase
    data object Ended : PlaybackPhase
    data class Recovering(val attempt: Int, val category: PlaybackErrorCategory) : PlaybackPhase
    data object WaitingForNetwork : PlaybackPhase
    data class Failed(val error: PlaybackErrorInfo) : PlaybackPhase
    data object Released : PlaybackPhase
}

sealed interface PlaybackEvent {
    data class LoadRequested(val contentId: String) : PlaybackEvent
    data object ControllerConnected : PlaybackEvent
    data object PlayerBuffering : PlaybackEvent
    data class PlayerReady(val playWhenReady: Boolean) : PlaybackEvent
    data object PlayerEnded : PlaybackEvent
    data object FirstFrameRendered : PlaybackEvent
    data class PlayerError(val error: PlaybackErrorInfo) : PlaybackEvent
    data object NetworkLost : PlaybackEvent
    data object NetworkAvailable : PlaybackEvent
    data object RetryRequested : PlaybackEvent
    data object RetryTimerFired : PlaybackEvent
    data object Released : PlaybackEvent
}

/** Side effects the Media3 implementation executes. The reducer itself performs none. */
sealed interface PlaybackEffect {
    data class Reprepare(val refreshPlaybackUrl: Boolean, val capResolution: Boolean, val forceDecoderFallback: Boolean) : PlaybackEffect
    data class ScheduleRetry(val delayMs: Long) : PlaybackEffect
    data object CancelRetry : PlaybackEffect
    data class ReportRecovery(val category: PlaybackErrorCategory, val attempt: Int) : PlaybackEffect
    data class ReportFatal(val error: PlaybackErrorInfo) : PlaybackEffect
}

data class MachineState(
    val phase: PlaybackPhase = PlaybackPhase.Idle,
    val hasRenderedFirstFrame: Boolean = false,
    val retryAttempts: Int = 0,
    val isOnline: Boolean = true,
    val pendingRecovery: RecoveryDecision.Retry? = null,
)

data class Transition(val state: MachineState, val effects: List<PlaybackEffect> = emptyList())

/**
 * Pure reducer: (state, event) -> (state, effects). Exhaustively unit-tested on the JVM.
 * Recovery decisions are delegated to [RecoveryPolicy] so policy and mechanics evolve separately.
 */
class PlaybackStateMachine(private val policy: RecoveryPolicy = RecoveryPolicy()) {

    fun reduce(state: MachineState, event: PlaybackEvent): Transition {
        if (state.phase == PlaybackPhase.Released && event !is PlaybackEvent.LoadRequested) {
            return Transition(state) // A released engine ignores everything except a new load.
        }
        return when (event) {
            is PlaybackEvent.LoadRequested -> Transition(
                MachineState(phase = PlaybackPhase.Connecting, isOnline = state.isOnline),
                listOf(PlaybackEffect.CancelRetry),
            )

            PlaybackEvent.ControllerConnected -> Transition(state.copy(phase = PlaybackPhase.Preparing))

            PlaybackEvent.PlayerBuffering -> Transition(
                state.copy(phase = PlaybackPhase.Buffering(initial = !state.hasRenderedFirstFrame)),
            )

            is PlaybackEvent.PlayerReady -> Transition(
                state.copy(
                    phase = if (event.playWhenReady) PlaybackPhase.Playing else PlaybackPhase.Paused,
                    // A successful READY after recovery resets the budget.
                    retryAttempts = if (state.phase is PlaybackPhase.Recovering) 0 else state.retryAttempts,
                    pendingRecovery = null,
                ),
            )

            PlaybackEvent.PlayerEnded -> Transition(state.copy(phase = PlaybackPhase.Ended))

            PlaybackEvent.FirstFrameRendered -> Transition(state.copy(hasRenderedFirstFrame = true))

            is PlaybackEvent.PlayerError -> onError(state, event.error)

            PlaybackEvent.NetworkLost -> {
                val waiting = state.phase is PlaybackPhase.Recovering && state.pendingRecovery?.requiresNetwork == true
                Transition(
                    state.copy(
                        isOnline = false,
                        phase = if (waiting) PlaybackPhase.WaitingForNetwork else state.phase,
                    ),
                    if (waiting) listOf(PlaybackEffect.CancelRetry) else emptyList(),
                )
            }

            PlaybackEvent.NetworkAvailable -> {
                val online = state.copy(isOnline = true)
                if (state.phase == PlaybackPhase.WaitingForNetwork) {
                    val pending = state.pendingRecovery
                    Transition(
                        online.copy(phase = PlaybackPhase.Recovering(state.retryAttempts, pending?.category ?: PlaybackErrorCategory.NETWORK)),
                        listOf(reprepare(pending)),
                    )
                } else {
                    Transition(online)
                }
            }

            PlaybackEvent.RetryTimerFired -> {
                if (state.phase !is PlaybackPhase.Recovering) return Transition(state)
                if (!state.isOnline && state.pendingRecovery?.requiresNetwork == true) {
                    Transition(state.copy(phase = PlaybackPhase.WaitingForNetwork))
                } else {
                    Transition(state, listOf(reprepare(state.pendingRecovery)))
                }
            }

            PlaybackEvent.RetryRequested -> {
                if (state.phase !is PlaybackPhase.Failed) return Transition(state)
                // Manual retry gets a fresh budget and refreshes the URL in case it expired.
                Transition(
                    state.copy(phase = PlaybackPhase.Recovering(1, PlaybackErrorCategory.UNKNOWN), retryAttempts = 0, pendingRecovery = null),
                    listOf(PlaybackEffect.Reprepare(refreshPlaybackUrl = true, capResolution = false, forceDecoderFallback = false)),
                )
            }

            PlaybackEvent.Released -> Transition(
                MachineState(phase = PlaybackPhase.Released, isOnline = state.isOnline),
                listOf(PlaybackEffect.CancelRetry),
            )
        }
    }

    private fun onError(state: MachineState, error: PlaybackErrorInfo): Transition {
        val attempt = state.retryAttempts + 1
        return when (val decision = policy.decide(error.category, attempt, state.isOnline)) {
            is RecoveryDecision.Retry -> {
                val phase = if (decision.requiresNetwork && !state.isOnline) {
                    PlaybackPhase.WaitingForNetwork
                } else {
                    PlaybackPhase.Recovering(attempt, error.category)
                }
                val effects = buildList {
                    add(PlaybackEffect.ReportRecovery(error.category, attempt))
                    if (phase !is PlaybackPhase.WaitingForNetwork) add(PlaybackEffect.ScheduleRetry(decision.delayMs))
                }
                Transition(state.copy(phase = phase, retryAttempts = attempt, pendingRecovery = decision), effects)
            }

            RecoveryDecision.Fail -> Transition(
                state.copy(phase = PlaybackPhase.Failed(error.copy(retryable = error.retryable)), pendingRecovery = null),
                listOf(PlaybackEffect.ReportFatal(error)),
            )
        }
    }

    private fun reprepare(decision: RecoveryDecision.Retry?) = PlaybackEffect.Reprepare(
        refreshPlaybackUrl = decision?.refreshPlaybackUrl ?: false,
        capResolution = decision?.capResolution ?: false,
        forceDecoderFallback = decision?.forceDecoderFallback ?: false,
    )
}
