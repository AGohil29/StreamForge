package dev.streamforge.app

import android.util.Log
import dev.streamforge.core.security.LogRedaction
import timber.log.Timber

/** Every log line is redacted (tokens, JWTs, emails). Release keeps only warnings and errors. */
object LoggingTrees {
    fun create(debug: Boolean): Timber.Tree = if (debug) RedactingDebugTree() else ReleaseTree()

    private class RedactingDebugTree : Timber.DebugTree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) =
            super.log(priority, tag, LogRedaction.redact(message), t)
    }

    private class ReleaseTree : Timber.Tree() {
        override fun isLoggable(tag: String?, priority: Int) = priority >= Log.WARN
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            Log.println(priority, tag ?: "StreamForge", LogRedaction.redact(message))
        }
    }
}
