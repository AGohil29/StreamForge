package dev.streamforge.feature.mylist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.component.SfTag
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.ForgeColors
import dev.streamforge.core.domain.repository.DevControls
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.WatchlistRepository
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.TitleSummary
import dev.streamforge.core.navigation.DetailsKey
import dev.streamforge.core.navigation.DevToolsKey
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.ProfilePickerKey
import dev.streamforge.core.navigation.SettingsKey
import dev.streamforge.core.ui.PosterCard
import dev.streamforge.core.ui.ProfileAvatar
import dev.streamforge.core.ui.TitleRail
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.util.Optional
import javax.inject.Inject

data class MySpaceUiState(val profile: Profile? = null, val watchlist: List<TitleSummary> = emptyList(), val history: List<TitleSummary> = emptyList(), val devToolsAvailable: Boolean = false)

@HiltViewModel
class MySpaceViewModel @Inject constructor(
    profiles: ProfileRepository,
    watchlist: WatchlistRepository,
    progress: PlaybackProgressRepository,
    devControls: Optional<DevControls>,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<MySpaceUiState> = profiles.activeProfile.flatMapLatest { p ->
        if (p == null) {
            flowOf(MySpaceUiState())
        } else {
            combine(watchlist.watchlist(p.id), progress.history(p.id)) { w, h ->
                MySpaceUiState(p, w.filter { it.maturity.rank <= p.maxMaturityRank }, h.filter { it.maturity.rank <= p.maxMaturityRank }, devControls.isPresent)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MySpaceUiState())
}

private val GridPadding = 16.dp

/** Lets a row reach the screen edges inside a padded grid. `padding` does not accept negative values. */
private fun Modifier.fullBleed(horizontal: Dp) = layout { measurable, constraints ->
    val extra = horizontal.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = extra * 2))
    layout(constraints.constrainWidth(placeable.width - extra * 2), placeable.height) { placeable.place(-extra, 0) }
}

@Composable
fun MySpaceRoute(viewModel: MySpaceViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        contentPadding = PaddingValues(GridPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().safeDrawingPadding().testTag("myspace_grid"),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                state.profile?.let { ProfileAvatar(it.name, it.avatarSeed, size = 56.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.profile?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                    if (state.profile?.isKids == true) SfTag("KIDS PROFILE")
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SfSecondaryButton("Switch profile", onClick = { navigator.replaceAll(ProfilePickerKey) }, icon = SfIcons.Person)
                SfSecondaryButton("Settings", onClick = { navigator.navigate(SettingsKey) }, icon = SfIcons.Tune)
            }
        }
        if (state.devToolsAvailable) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SfSecondaryButton("Developer tools · QoE dashboard", onClick = { navigator.navigate(DevToolsKey) }, icon = SfIcons.Info, modifier = Modifier.testTag("open_devtools"))
            }
        }
        if (state.history.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TitleRail("Recently watched", state.history, onTitleClick = { navigator.navigate(DetailsKey(it)) }, modifier = Modifier.fullBleed(GridPadding).testTag("history_rail"))
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("My List", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 8.dp))
        }
        if (state.watchlist.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Titles you add to My List appear here.", style = MaterialTheme.typography.bodyMedium, color = ForgeColors.Fog)
            }
        }
        items(state.watchlist, key = { it.id }) { PosterCard(it, onClick = { id -> navigator.navigate(DetailsKey(id)) }, width = 110.dp) }
    }
}
