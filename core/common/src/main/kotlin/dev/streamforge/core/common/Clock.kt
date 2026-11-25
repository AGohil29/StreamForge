package dev.streamforge.core.common

/**
 * Time source abstraction so token expiry, download expiry and QoE timings are testable.
 * [elapsedRealtimeMs] is monotonic (never use wall time for durations).
 */
interface Clock {
    fun nowEpochMs(): Long
    fun elapsedRealtimeMs(): Long
}

class SystemClock : Clock {
    override fun nowEpochMs(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeMs(): Long = System.nanoTime() / 1_000_000
}
