package dev.streamforge.feature.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.streamforge.core.designsystem.component.MaturityBadge
import dev.streamforge.core.designsystem.component.SfMessageState
import dev.streamforge.core.designsystem.component.SfPrimaryButton
import dev.streamforge.core.designsystem.component.SfProgressBar
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.model.DownloadItem
import dev.streamforge.core.model.DownloadState
import dev.streamforge.core.model.Episode
import dev.streamforge.core.navigation.DetailsKey
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.PlayerKey
import dev.streamforge.core.ui.PosterCard
import dev.streamforge.core.ui.SfImage

@Composable
fun DetailsRoute(key: DetailsKey) {
    val viewModel = hiltViewModel<DetailsViewModel, DetailsViewModel.Factory>(key = key.titleId) { it.create(key.titleId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val snackbar = remember { SnackbarHostState() }
    // Android 13+: ask for notification permission in context, right before the first download, so the
    // download progress notification is visible. Downloads still work if the user declines.
    val context = androidx.compose.ui.platform.LocalContext.current
    var pendingDownload by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { _ ->
        pendingDownload?.let(viewModel::download)
        pendingDownload = null
    }
    val startDownload: (String) -> Unit = { id ->
        val needsAsk = android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needsAsk) {
            pendingDownload = id
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.download(id)
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }
    Box(Modifier.fillMaxSize()) {
        DetailsScreen(
            state = state,
            onBack = navigator::back,
            onPlay = { id, pos -> navigator.navigate(PlayerKey(id, pos)) },
            onToggleWatchlist = viewModel::toggleWatchlist,
            onSeason = viewModel::selectSeason,
            onDownload = startDownload,
            onRelated = { navigator.navigate(DetailsKey(it)) },
            onRetry = viewModel::refresh,
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
    }
}

@Composable
fun DetailsScreen(
    state: DetailsUiState,
    onBack: () -> Unit,
    onPlay: (String, Long?) -> Unit,
    onToggleWatchlist: () -> Unit,
    onSeason: (Int) -> Unit,
    onDownload: (String) -> Unit,
    onRelated: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val d = state.details
    when {
        d == null && state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

        d == null && state.unavailable -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            SfMessageState("Not available", "This title isn't available on this profile.", actionLabel = "Go back", onAction = onBack)
        }

        d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            SfMessageState("Couldn't load title", state.error ?: "Try again.", actionLabel = "Retry", onAction = onRetry)
        }

        else -> LazyColumn(Modifier.fillMaxSize().testTag("details_list"), contentPadding = PaddingValues(bottom = 32.dp)) {
            item(key = "header") {
                Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)) {
                    SfImage(d.summary.artwork.backdropUrl, null, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to ForgeColors.Ash)))
                    IconButton(onClick = onBack, modifier = Modifier.safeDrawingPadding().padding(4.dp)) {
                        Icon(SfIcons.Back, contentDescription = "Back", tint = ForgeColors.Bone)
                    }
                }
            }
            item(key = "info") {
                Column(Modifier.padding(16.dp).widthIn(max = 840.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(d.summary.name, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${d.summary.year}", style = MaterialTheme.typography.labelMedium, color = ForgeColors.Fog)
                        MaturityBadge(d.summary.maturity.label)
                        d.summary.runtimeMinutes?.let { Text("$it min", style = MaterialTheme.typography.labelMedium, color = ForgeColors.Fog) }
                        if (d.isSeries) Text("${d.seasons.size} season${if (d.seasons.size == 1) "" else "s"}", style = MaterialTheme.typography.labelMedium, color = ForgeColors.Fog)
                    }
                    state.playAction?.let { a ->
                        SfPrimaryButton(a.label, onClick = { onPlay(a.contentId, a.startPositionMs) }, icon = SfIcons.Play, modifier = Modifier.fillMaxWidth().testTag("details_play"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SfSecondaryButton(
                            if (state.inWatchlist) "In My List" else "My List",
                            onClick = onToggleWatchlist,
                            icon = if (state.inWatchlist) SfIcons.Check else SfIcons.Add,
                            modifier = Modifier.weight(1f).testTag("details_watchlist"),
                        )
                        if (!d.isSeries) {
                            DownloadButton(state.downloads[d.id], onClick = { onDownload(d.id) }, modifier = Modifier.weight(1f))
                        }
                    }
                    Text(d.synopsis, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    if (d.genres.isNotEmpty()) Text(d.genres.joinToString(" · ") { it.name }, style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog)
                    if (d.cast.isNotEmpty()) Text("Cast: ${d.cast.joinToString()}", style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog)
                    d.attribution?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ForgeColors.Smoke) }
                }
            }
            if (d.isSeries) {
                item(key = "seasons") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(d.seasons, key = { it.number }) { s ->
                            FilterChip(selected = s.number == state.selectedSeason, onClick = { onSeason(s.number) }, label = { Text(s.name) })
                        }
                    }
                }
                items(state.seasonEpisodes, key = { it.id }, contentType = { "episode" }) { ep ->
                    EpisodeRow(
                        ep = ep,
                        progress = state.progress[ep.id]?.let { p -> if (p.durationMs > 0) p.positionMs.toFloat() / p.durationMs else 0f },
                        download = state.downloads[ep.id],
                        onPlay = { onPlay(ep.id, state.progress[ep.id]?.takeIf { !it.completed }?.positionMs) },
                        onDownload = { onDownload(ep.id) },
                    )
                }
            }
            if (state.related.isNotEmpty()) {
                item(key = "related") {
                    Column(Modifier.padding(top = 16.dp)) {
                        Text("More like this", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.related, key = { it.id }) { PosterCard(it, onRelated) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(ep: Episode, progress: Float?, download: DownloadItem?, onPlay: () -> Unit, onDownload: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Episode ${ep.number}, ${ep.name}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(140.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small)) {
            SfImage(ep.stillUrl, null, Modifier.fillMaxSize())
            progress?.let { SfProgressBar(it, Modifier.align(Alignment.BottomCenter).padding(4.dp)) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${ep.number}. ${ep.name}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${ep.runtimeMinutes} min", style = MaterialTheme.typography.bodySmall, color = ForgeColors.Fog)
        }
        IconButton(onClick = onDownload) {
            Icon(
                if (download?.state == DownloadState.COMPLETED) SfIcons.Check else SfIcons.Download,
                contentDescription = downloadLabel(download),
                tint = if (download != null) ForgeColors.Ember else ForgeColors.Fog,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun DownloadButton(item: DownloadItem?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SfSecondaryButton(
        text = downloadLabel(item),
        onClick = onClick,
        icon = if (item?.state == DownloadState.COMPLETED) SfIcons.Check else SfIcons.Download,
        enabled = item == null || item.state == DownloadState.FAILED,
        modifier = modifier.testTag("details_download"),
    )
}

private fun downloadLabel(item: DownloadItem?) = when (item?.state) {
    null -> "Download"
    DownloadState.COMPLETED -> "Downloaded"
    DownloadState.DOWNLOADING -> "${item.percent.toInt()}%"
    DownloadState.QUEUED, DownloadState.WAITING_FOR_REQUIREMENTS -> "Queued"
    DownloadState.PAUSED -> "Paused"
    DownloadState.FAILED -> "Retry download"
    DownloadState.REMOVING -> "Removing"
    DownloadState.EXPIRED -> "Expired"
}
