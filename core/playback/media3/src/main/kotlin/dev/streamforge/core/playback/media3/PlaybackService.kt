package dev.streamforge.core.playback.media3

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import timber.log.Timber
import javax.inject.Inject

/**
 * Owns the ExoPlayer for as long as anything is bound or playing (ADR-02). Because the player lives
 * here, rotation / activity recreation / PiP never touch it: the UI just re-binds a surface.
 */
@UnstableApi
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject lateinit var components: PlaybackComponents

    @Inject lateinit var coordinator: PlaybackCoordinator

    private val scope = MainScope()
    private var session: MediaSession? = null
    private var exo: ExoPlayer? = null

    override fun onCreate() {
        super.onCreate()
        val player = components.newPlayer()
        exo = player
        coordinator.attach(player)
        val forwarding = PreloadAwarePlayer(player, components.preloadManager, components.mediaSourceFactory, coordinator::onSourceChosen)
        val launch = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        session = MediaSession.Builder(this, forwarding)
            .setCallback(SessionCallback())
            .apply { launch?.let { setSessionActivity(it) } }
            .build()
        Timber.d("PlaybackService created")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Product decision 3.2a: no background playback. Swiping the task away stops everything. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        coordinator.detach()
        session?.run {
            player.release()
            release()
        }
        session = null
        exo = null
        scope.cancel()
        super.onDestroy()
        Timber.d("PlaybackService destroyed")
    }

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            Timber.d("onConnect ${controller.packageName} notif=${session.isMediaNotificationController(controller)}")
            // Our own app (and the system UI) gets full control plus custom commands; Media3 1.11
            // gives untrusted controllers read-only access by default.
            val commands: SessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_RETRY, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        /** When our own UI unbinds and nothing is playing, stop: no background playback (3.2a). */
        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            Timber.d("onDisconnected ${controller.packageName} notif=${session.isMediaNotificationController(controller)} pwr=${session.player.playWhenReady}")
            // Media3's own notification controller shares our package name: ignore it, or the service
            // stops itself the moment the notification controller cycles (found on-device).
            if (controller.packageName != packageName || session.isMediaNotificationController(controller)) return
            val appControllersLeft = session.connectedControllers.any {
                it.packageName == packageName && !session.isMediaNotificationController(it) && it != controller
            }
            if (!appControllersLeft && !session.player.playWhenReady) pauseAllPlayersAndStopSelf()
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            // Controllers send only ids; the session resolves URLs, DRM and subtitles itself.
            val first = mediaItems.firstOrNull() ?: return@future MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0)
            val item = coordinator.resolve(first.mediaId)
                ?: return@future MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0)
            val start = coordinator.beginSession(first.mediaId, startPositionMs)
            MediaSession.MediaItemsWithStartPosition(listOf(item), 0, start)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            mediaItems.mapNotNull { coordinator.resolve(it.mediaId) }.toMutableList()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_RETRY) {
                coordinator.retryFromUser()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    companion object {
        const val ACTION_RETRY = "dev.streamforge.playback.RETRY"
    }
}
