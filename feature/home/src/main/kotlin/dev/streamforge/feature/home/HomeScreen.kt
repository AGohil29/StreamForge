package dev.streamforge.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.streamforge.core.designsystem.component.MaturityBadge
import dev.streamforge.core.designsystem.component.SfMessageState
import dev.streamforge.core.designsystem.component.SfPrimaryButton
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.component.SkeletonBlock
import dev.streamforge.core.designsystem.component.Wordmark
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.model.ContinueWatchingItem
import dev.streamforge.core.model.TitleSummary
import dev.streamforge.core.navigation.DetailsKey
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.PlayerKey
import dev.streamforge.core.ui.ContinueWatchingCard
import dev.streamforge.core.ui.RailHeader
import dev.streamforge.core.ui.RailSkeleton
import dev.streamforge.core.ui.SfImage
import dev.streamforge.core.ui.TitleRail

@Composable
fun HomeRoute(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    HomeScreen(
        state = state,
        onRefresh = { viewModel.refresh(force = true) },
        onTitle = { navigator.navigate(DetailsKey(it)) },
        onPlay = { navigator.navigate(PlayerKey(it)) },
        onResume = { navigator.navigate(PlayerKey(it.contentId, it.positionMs)) },
        onToggleWatchlist = viewModel::toggleFeaturedWatchlist,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onTitle: (String) -> Unit,
    onPlay: (String) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onToggleWatchlist: () -> Unit,
) {
    when (state) {
        HomeUiState.Loading -> HomeSkeleton()

        is HomeUiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            SfMessageState(
                title = if (state.isOffline) "You're offline" else "Home didn't load",
                message = state.message,
                actionLabel = "Try again",
                onAction = onRefresh,
            )
        }

        is HomeUiState.Content -> PullToRefreshBox(isRefreshing = state.isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().testTag("home_list"), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "hero", contentType = "hero") {
                    Hero(state.feed.featured, state.featuredInWatchlist, onPlay, onTitle, onToggleWatchlist)
                }
                if (state.isOffline || state.refreshError != null) {
                    item(key = "banner", contentType = "banner") {
                        Text(
                            state.refreshError ?: "You're offline. Showing saved content.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeColors.Ash,
                            modifier = Modifier.fillMaxWidth().background(ForgeColors.EmberBright).padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                if (state.feed.continueWatching.isNotEmpty()) {
                    item(key = "continue", contentType = "continue") {
                        Column(Modifier.padding(top = 12.dp)) {
                            RailHeader("Continue watching for ${state.profileName}")
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(state.feed.continueWatching, key = { it.contentId }, contentType = { "cw" }) { ContinueWatchingCard(it, onResume) }
                            }
                        }
                    }
                }
                items(state.feed.rails, key = { it.id }, contentType = { "rail" }) { rail ->
                    TitleRail(rail.label, rail.items, onTitle, Modifier.padding(top = 12.dp).testTag("rail_${rail.id}"))
                }
            }
        }
    }
}

@Composable
private fun Hero(
    featured: TitleSummary?,
    inWatchlist: Boolean,
    onPlay: (String) -> Unit,
    onTitle: (String) -> Unit,
    onToggleWatchlist: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Wide windows (tablets/unfolded) get a cinematic 21:9 hero; phones get 4:5.
        val ratio = if (maxWidth > 600.dp) 21f / 9f else 4f / 5f
        Box(Modifier.fillMaxWidth().heightIn(max = 560.dp).aspectRatio(ratio, matchHeightConstraintsFirst = true)) {
            if (featured != null) {
                SfImage(featured.artwork.backdropUrl, contentDescription = null, modifier = Modifier.fillMaxSize())
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.25f to Color.Transparent, 0.6f to Color.Transparent, 1f to ForgeColors.Ash),
                ),
            )
            Wordmark(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(16.dp))
            if (featured != null) {
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(featured.name, style = MaterialTheme.typography.displayMedium, color = ForgeColors.Bone, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        MaturityBadge(featured.maturity.label)
                        Text("${featured.year}", style = MaterialTheme.typography.labelMedium, color = ForgeColors.Fog)
                        featured.runtimeMinutes?.let { Text("$it min", style = MaterialTheme.typography.labelMedium, color = ForgeColors.Fog) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SfPrimaryButton("Play", onClick = { onPlay(featured.id) }, icon = SfIcons.Play, modifier = Modifier.testTag("hero_play"))
                        SfSecondaryButton(if (inWatchlist) "In My List" else "My List", onClick = onToggleWatchlist, icon = if (inWatchlist) SfIcons.Check else SfIcons.Add)
                        SfSecondaryButton("Info", onClick = { onTitle(featured.id) }, icon = SfIcons.Info)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(Modifier.fillMaxSize()) {
        SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(4f / 5f).heightIn(max = 420.dp))
        Spacer(Modifier.height(16.dp))
        repeat(3) { RailSkeleton() }
    }
}
