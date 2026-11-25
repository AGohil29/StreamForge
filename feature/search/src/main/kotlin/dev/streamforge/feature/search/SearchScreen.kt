package dev.streamforge.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import dev.streamforge.core.designsystem.component.SfMessageState
import dev.streamforge.core.designsystem.component.SfTextButton
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.model.ContentType
import dev.streamforge.core.navigation.DetailsKey
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.ui.PosterCard

@Composable
fun SearchRoute(viewModel: SearchViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val results = viewModel.results.collectAsLazyPagingItems()
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        OutlinedTextField(
            value = state.text,
            onValueChange = viewModel::onText,
            placeholder = { Text("Titles, people, genres") },
            leadingIcon = { Icon(SfIcons.Search, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("search_field"),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(selected = state.type == null, onClick = { viewModel.onType(null) }, label = { Text("All") }) }
            item { FilterChip(selected = state.type == ContentType.MOVIE, onClick = { viewModel.onType(ContentType.MOVIE) }, label = { Text("Movies") }) }
            item { FilterChip(selected = state.type == ContentType.SERIES, onClick = { viewModel.onType(ContentType.SERIES) }, label = { Text("Series") }) }
            items(state.genres, key = { it.id }) { g -> FilterChip(selected = state.genreId == g.id, onClick = { viewModel.onGenre(g.id) }, label = { Text(g.name) }) }
        }
        if (state.text.isBlank() && state.recent.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Recent searches", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.recent.forEach { q -> SfTextButton(q, onClick = { viewModel.onText(q) }) }
            }
        }
        Box(Modifier.fillMaxSize()) {
            val refresh = results.loadState.refresh
            when {
                refresh is LoadState.Error && results.itemCount == 0 -> SfMessageState(
                    "Search is unavailable",
                    "Check your connection. Results you searched before are still available offline.",
                    actionLabel = "Retry",
                    onAction = { results.retry() },
                    modifier = Modifier.align(Alignment.Center),
                )

                refresh is LoadState.NotLoading && results.itemCount == 0 && results.loadState.append.endOfPaginationReached -> SfMessageState(
                    "No matches",
                    "Try a different title, person or genre.",
                    icon = SfIcons.Search,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("search_results"),
                ) {
                    items(results.itemCount, key = results.itemKey { it.id }, contentType = { "poster" }) { index ->
                        results[index]?.let { t ->
                            PosterCard(t, onClick = {
                                viewModel.onResultOpened()
                                navigator.navigate(DetailsKey(it))
                            }, width = 110.dp)
                        }
                    }
                    if (results.loadState.append is LoadState.Loading || refresh is LoadState.Loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                    }
                }
            }
        }
    }
}
