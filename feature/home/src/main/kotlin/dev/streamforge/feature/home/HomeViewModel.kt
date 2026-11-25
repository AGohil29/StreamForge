package dev.streamforge.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.domain.repository.NetworkMonitor
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.WatchlistRepository
import dev.streamforge.core.domain.usecase.GetHomeFeedUseCase
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.HomeFeed
import dev.streamforge.core.playback.PreloadCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Content(
        val feed: HomeFeed,
        val profileName: String,
        val isKids: Boolean,
        val featuredInWatchlist: Boolean,
        val isOffline: Boolean,
        val isRefreshing: Boolean,
        val refreshError: String?,
    ) : HomeUiState
    data class Error(val message: String, val isOffline: Boolean) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    getHomeFeed: GetHomeFeedUseCase,
    private val profiles: ProfileRepository,
    private val catalog: CatalogRepository,
    private val watchlist: WatchlistRepository,
    private val preload: PreloadCoordinator,
    network: NetworkMonitor,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)
    private val refreshError = MutableStateFlow<DomainError?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val featuredInWatchlist = combine(profiles.activeProfile.filterNotNull(), getHomeFeed().map { it?.featured?.id }.distinctUntilChanged()) { p, id -> p to id }
        .flatMapLatest { (p, id) -> if (id == null) flowOf(false) else watchlist.isInWatchlist(p.id, id) }

    val state: StateFlow<HomeUiState> = combine(
        getHomeFeed(),
        profiles.activeProfile,
        combine(refreshing, refreshError, ::Pair),
        network.status,
        featuredInWatchlist,
    ) { feed, profile, (isRefreshing, error), net, inList ->
        when {
            feed != null && profile != null -> HomeUiState.Content(
                feed = feed,
                profileName = profile.name,
                isKids = profile.isKids,
                featuredInWatchlist = inList,
                isOffline = !net.isOnline,
                isRefreshing = isRefreshing,
                refreshError = error?.let { messageFor(it) },
            )

            error != null && !isRefreshing -> HomeUiState.Error(messageFor(error), !net.isOnline)

            else -> HomeUiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    init {
        refresh(force = false)
        // Warm the hero title so pressing Play starts faster (D1: in-process preload).
        viewModelScope.launch {
            getHomeFeed().map { it?.featured?.id }.filterNotNull().distinctUntilChanged().collect { preload.setPreloadCandidates(listOf(it)) }
        }
        // Network came back: revalidate.
        viewModelScope.launch {
            network.status.map { it.isOnline }.distinctUntilChanged().collect { online -> if (online && refreshError.value != null) refresh(force = true) }
        }
    }

    fun refresh(force: Boolean = true) {
        viewModelScope.launch {
            val profile = profiles.activeProfile.filterNotNull().first()
            refreshing.value = true
            val r = catalog.refreshHome(profile, force)
            refreshError.value = (r as? DataResult.Failure)?.error
            refreshing.value = false
            catalog.refreshGenres()
        }
    }

    fun toggleFeaturedWatchlist() {
        val content = state.value as? HomeUiState.Content ?: return
        val id = content.feed.featured?.id ?: return
        viewModelScope.launch {
            val profile = profiles.activeProfile.filterNotNull().first()
            watchlist.setInWatchlist(profile.id, id, !content.featuredInWatchlist)
        }
    }

    override fun onCleared() {
        preload.clear()
    }

    private fun messageFor(e: DomainError) = when (e) {
        DomainError.Offline -> "You're offline. Showing what's saved on this device."
        DomainError.Timeout -> "The connection is slow. Showing saved content."
        is DomainError.Server -> "We couldn't refresh right now."
        else -> "Something went wrong loading Home."
    }
}
