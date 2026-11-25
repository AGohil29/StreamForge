package dev.streamforge.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.SearchHistoryRepository
import dev.streamforge.core.model.ContentType
import dev.streamforge.core.model.Genre
import dev.streamforge.core.model.SearchQuery
import dev.streamforge.core.model.TitleSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val text: String = "",
    val type: ContentType? = null,
    val genreId: String? = null,
    val genres: List<Genre> = emptyList(),
    val recent: List<String> = emptyList(),
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val catalog: CatalogRepository,
    profiles: ProfileRepository,
    private val history: SearchHistoryRepository,
) : ViewModel() {

    private val text = saved.getStateFlow("q", "")
    private val type = saved.getStateFlow<String?>("type", null)
    private val genre = saved.getStateFlow<String?>("genre", null)

    val state: StateFlow<SearchUiState> = combine(text, type, genre, catalog.genres(), history.recent) { t, ty, g, genres, recent ->
        SearchUiState(t, ty?.let { ContentType.valueOf(it) }, g, genres.filter { it.id != "lab" }, recent)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    /** Debounced so typing doesn't fire a request per keystroke; flatMapLatest cancels stale queries. */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val results: Flow<PagingData<TitleSummary>> = combine(
        combine(text.debounce(300), type, genre) { t, ty, g -> SearchQuery(t.trim(), ty?.let { ContentType.valueOf(it) }, g) }.distinctUntilChanged(),
        profiles.activeProfile.filterNotNull(),
    ) { q, p -> q to p.maxMaturityRank }
        .distinctUntilChanged()
        .flatMapLatest { (q, rank) -> catalog.search(q, rank) }
        .cachedIn(viewModelScope)

    fun onText(value: String) {
        saved["q"] = value.take(80)
    }
    fun onType(value: ContentType?) {
        saved["type"] = value?.name
    }
    fun onGenre(value: String?) {
        saved["genre"] = if (genre.value == value) null else value
    }
    fun onResultOpened() = viewModelScope.launch { history.add(text.value) }
}
