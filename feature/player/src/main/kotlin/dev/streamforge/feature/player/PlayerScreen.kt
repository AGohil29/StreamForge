package dev.streamforge.feature.player

import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import dev.streamforge.core.designsystem.component.SfPrimaryButton
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.PlayerKey
import dev.streamforge.core.playback.PlaybackPhase
import dev.streamforge.core.playback.PlaybackSnapshot
import dev.streamforge.core.ui.LocalPipHost
import java.util.Locale

@Composable
fun PlayerRoute(key: PlayerKey) {
    val viewModel = hiltViewModel<PlayerViewModel, PlayerViewModel.Factory>(key = "player-${key.contentId}") {
        it.create(key.contentId, key.startPositionMs)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val surfacePlayer by viewModel.surfacePlayer.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val pip = LocalPipHost.current
    val inPip by (pip?.isInPictureInPicture ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsStateWithLifecycle()
    val playback = state.playback

    PlayerWindowEffects(isPlaying = playback.isPlaying, secure = playback.isDrmProtected)

    // Background without PiP → pause (product decision 3.2a). PiP keeps playing.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, pip) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && pip?.isInPictureInPicture?.value != true) viewModel.onBackgrounded()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val view = LocalView.current
    LaunchedEffect(inPip) { viewModel.onPictureInPicture(inPip, view.height) }

    var surfaceRect by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(playback.isPlaying, surfaceRect) { pip?.updatePip(enabled = playback.isPlaying, sourceRect = surfaceRect) }
    DisposableEffect(pip) { onDispose { pip?.updatePip(false, null) } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player_root")
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { viewModel.toggleControls() },
                    onDoubleTap = { o -> viewModel.seekBy(if (o.x < size.width / 2) -10_000 else 10_000) },
                )
            },
    ) {
        surfacePlayer?.let { p ->
            // SurfaceView: required for secure (DRM L1) decoders and the most power-efficient path.
            ContentFrame(
                player = p,
                modifier = Modifier.fillMaxSize().onGloballyPositioned { c ->
                    val b = c.boundsInWindow()
                    surfaceRect = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                },
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                contentScale = ContentScale.Fit,
            )
        }
        if (playback.isBuffering || playback.phase is PlaybackPhase.Recovering || playback.phase == PlaybackPhase.Connecting) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(56.dp).semantics { contentDescription = "Buffering" }, color = ForgeColors.Ember)
        }
        if (!inPip) {
            PhaseMessage(playback, onRetry = viewModel::retry, onBack = navigator::back, modifier = Modifier.align(Alignment.Center))
            AnimatedVisibility(state.overlay.controlsVisible || !playback.isPlaying, enter = fadeIn(), exit = fadeOut()) {
                Controls(
                    s = playback,
                    onBack = navigator::back,
                    onTogglePlay = viewModel::togglePlay,
                    onSeekBy = viewModel::seekBy,
                    onSeekTo = viewModel::seekTo,
                    onStats = viewModel::toggleStats,
                    onPip = { pip?.enterNow() },
                    onNext = viewModel::playNextNow,
                    viewModel = viewModel,
                )
            }
            if (playback.showSkipIntro) {
                SfSecondaryButton("Skip intro", onClick = viewModel::skipIntro, modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(end = 24.dp, bottom = 96.dp).testTag("skip_intro"))
            }
            state.overlay.nextEpisodeCountdown?.let { secs ->
                NextEpisodeCard(secs, onPlayNow = viewModel::playNextNow, onDismiss = viewModel::dismissCredits, modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(24.dp))
            }
            if (state.overlay.showStats) StatsOverlay(playback, Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(top = 56.dp, start = 12.dp))
        }
    }
}

@Composable
private fun PhaseMessage(s: PlaybackSnapshot, onRetry: () -> Unit, onBack: () -> Unit, modifier: Modifier) {
    when (val phase = s.phase) {
        PlaybackPhase.WaitingForNetwork -> Text(
            "Waiting for connection… playback resumes automatically.",
            color = ForgeColors.Bone,
            modifier = modifier.padding(top = 120.dp).background(Color.Black.copy(alpha = 0.6f)).padding(12.dp).testTag("waiting_network"),
        )

        is PlaybackPhase.Failed -> Column(
            modifier.widthIn(max = 420.dp).background(ForgeColors.Coal.copy(alpha = 0.92f), MaterialTheme.shapes.medium).padding(24.dp).testTag("player_error"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(phase.error.message, style = MaterialTheme.typography.titleMedium, color = ForgeColors.Bone)
            Text("Error ${phase.error.category.name.lowercase()} · ${phase.error.code}", style = MaterialTheme.typography.bodySmall, color = ForgeColors.Smoke)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (phase.error.retryable) SfPrimaryButton("Try again", onClick = onRetry, icon = SfIcons.Replay)
                SfSecondaryButton("Back", onClick = onBack)
            }
        }

        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Controls(
    s: PlaybackSnapshot,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onStats: () -> Unit,
    onPip: () -> Unit,
    onNext: () -> Unit,
    viewModel: PlayerViewModel,
) {
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(SfIcons.Back, "Close player", tint = ForgeColors.Bone) }
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium, color = ForgeColors.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                s.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog, maxLines = 1) }
            }
            IconButton(onClick = onStats, modifier = Modifier.testTag("stats_toggle")) { Icon(SfIcons.Info, "Stats for nerds", tint = ForgeColors.Bone) }
            IconButton(onClick = onPip) { Icon(SfIcons.Pip, "Picture in picture", tint = ForgeColors.Bone) }
        }
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onSeekBy(-10_000) }, modifier = Modifier.size(56.dp)) { Icon(SfIcons.Rewind10, "Back 10 seconds", tint = ForgeColors.Bone, modifier = Modifier.size(36.dp)) }
            IconButton(onClick = onTogglePlay, modifier = Modifier.size(72.dp).testTag("play_pause").semantics { stateDescription = if (s.isPlaying) "Playing" else "Paused" }) {
                Icon(if (s.isPlaying) SfIcons.Pause else SfIcons.Play, if (s.isPlaying) "Pause" else "Play", tint = ForgeColors.Bone, modifier = Modifier.size(56.dp))
            }
            IconButton(onClick = { onSeekBy(10_000) }, modifier = Modifier.size(56.dp)) { Icon(SfIcons.Forward10, "Forward 10 seconds", tint = ForgeColors.Bone, modifier = Modifier.size(36.dp)) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            SeekBar(s, onSeekTo)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${format(s.positionMs)} / ${format(s.durationMs)}", style = MaterialTheme.typography.labelMedium, color = ForgeColors.Fog, modifier = Modifier.weight(1f))
                ControlChip("${s.speed}x") { sheet = "speed" }
                ControlChip("Audio & subtitles", Modifier.testTag("tracks_button")) { sheet = "tracks" }
                ControlChip(s.selectedQuality?.label ?: "Auto", Modifier.testTag("quality_button")) { sheet = "quality" }
                if (s.nextContentId != null) IconButton(onClick = onNext) { Icon(SfIcons.SkipNext, "Next episode", tint = ForgeColors.Bone) }
            }
        }
    }
    if (sheet != null) {
        ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = ForgeColors.Coal) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (sheet) {
                    "speed" -> {
                        SheetTitle("Playback speed")
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { sp ->
                            Option("${sp}x", s.speed == sp) {
                                viewModel.setSpeed(sp)
                                sheet = null
                            }
                        }
                    }

                    "quality" -> {
                        SheetTitle("Video quality")
                        Option("Auto (adaptive)", s.selectedQuality == null) {
                            viewModel.selectQuality(null)
                            sheet = null
                        }
                        s.videoQualities.forEach { q ->
                            Option("${q.label} · ${q.bitrate / 1000} kbps", s.selectedQuality?.height == q.height) {
                                viewModel.selectQuality(q)
                                sheet = null
                            }
                        }
                    }

                    "tracks" -> {
                        SheetTitle("Audio")
                        if (s.audioTracks.isEmpty()) Text("Default audio", color = ForgeColors.Fog)
                        s.audioTracks.forEach { a -> Option(a.label, s.selectedAudio?.id == a.id) { viewModel.selectAudio(a) } }
                        Spacer(Modifier.width(1.dp).padding(8.dp))
                        SheetTitle("Subtitles")
                        Option("Off", s.selectedSubtitle == null) { viewModel.selectSubtitle(null) }
                        s.subtitleTracks.forEach { t -> Option(t.label, s.selectedSubtitle?.id == t.id) { viewModel.selectSubtitle(t) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeekBar(s: PlaybackSnapshot, onSeekTo: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = s.durationMs.coerceAtLeast(1)
    val value = if (dragging) dragValue else (s.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Slider(
        value = value,
        onValueChange = {
            dragging = true
            dragValue = it
        },
        onValueChangeFinished = {
            onSeekTo((dragValue * duration).toLong())
            dragging = false
        },
        colors = SliderDefaults.colors(thumbColor = ForgeColors.Ember, activeTrackColor = ForgeColors.Ember, inactiveTrackColor = ForgeColors.Bone.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth().testTag("seek_bar").semantics { contentDescription = "Seek, ${format(s.positionMs)} of ${format(s.durationMs)}" },
    )
}

@Composable
private fun ControlChip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier) { Text(text, color = ForgeColors.Bone, style = MaterialTheme.typography.labelMedium) }
}

@Composable private fun SheetTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = ForgeColors.Bone, modifier = Modifier.padding(vertical = 8.dp))

@Composable
private fun Option(label: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (selected) ForgeColors.Ember else ForgeColors.Bone, modifier = Modifier.weight(1f))
            if (selected) Icon(SfIcons.Check, "Selected", tint = ForgeColors.Ember)
        }
    }
}

@Composable
private fun NextEpisodeCard(seconds: Int, onPlayNow: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    Column(modifier.background(ForgeColors.Coal.copy(alpha = 0.95f), MaterialTheme.shapes.medium).padding(16.dp).testTag("next_episode"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (seconds > 0) "Next episode in $seconds" else "Up next", style = MaterialTheme.typography.titleSmall, color = ForgeColors.Bone)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SfPrimaryButton("Play now", onClick = onPlayNow, icon = SfIcons.Play)
            SfSecondaryButton("Watch credits", onClick = onDismiss)
        }
    }
}

/** Stats for nerds: everything shown is read live from the player; nothing here is estimated by the UI. */
@Composable
private fun StatsOverlay(s: PlaybackSnapshot, modifier: Modifier) {
    val st = s.stats
    val lines = listOf(
        "Phase" to s.phase.toString().substringBefore("("),
        "Stream" to (st.streamLabel ?: "—"),
        "Video" to (st.videoFormat ?: "—"),
        "Resolution" to (st.resolution ?: "—"),
        "Bitrate" to (st.videoBitrate?.let { "${it / 1000} kbps" } ?: "—"),
        "Bandwidth est." to (st.bandwidthEstimate?.let { "${it / 1000} kbps" } ?: "—"),
        "Buffer ahead" to "${"%.1f".format(Locale.US, st.bufferedAheadMs / 1000f)} s",
        "Dropped frames" to st.droppedFrames.toString(),
        "Decoder" to (st.decoderName ?: "—"),
        "DRM" to (st.drm ?: "None"),
        "TTFF" to (st.ttffMs?.let { "$it ms" } ?: "—"),
        "Network" to (st.networkType ?: "—"),
    )
    Column(modifier.background(Color.Black.copy(alpha = 0.75f), MaterialTheme.shapes.small).padding(10.dp).testTag("stats_overlay")) {
        lines.forEach { (k, v) ->
            Text("$k: $v", color = ForgeColors.Bone, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Window policy while the player is visible: immersive, keep-screen-on while playing, FLAG_SECURE for
 * DRM content, landscape on phones only (Android 17 ignores orientation requests on ≥600dp anyway, D3).
 */
@Composable
private fun PlayerWindowEffects(isPlaying: Boolean, secure: Boolean) {
    val activity = LocalActivity.current ?: return
    val view = LocalView.current
    val config = LocalConfiguration.current
    DisposableEffect(activity) {
        val window = activity.window
        val insets = WindowCompat.getInsetsController(window, view)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets.hide(WindowInsetsCompat.Type.systemBars())
        if (config.smallestScreenWidthDp < 600) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            insets.show(WindowInsetsCompat.Type.systemBars())
            // Always hand orientation back to the system/user preference. Restoring a captured
            // "previous" value is fragile across restores and back-to-back players (found on-device).
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    DisposableEffect(isPlaying) {
        view.keepScreenOn = isPlaying
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(secure) {
        if (secure) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
}

private fun format(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}
