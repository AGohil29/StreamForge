package dev.streamforge.core.common

import kotlinx.coroutines.CancellationException

/** runCatching that never swallows coroutine cancellation. */
inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}
