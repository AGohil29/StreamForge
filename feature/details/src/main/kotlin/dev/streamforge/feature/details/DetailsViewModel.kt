package dev.streamforge.feature.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.domain.repository.DownloadRepository
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.domain.repository.SettingsRepository
import dev.streamforge.core.domain.repository.WatchlistRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.DownloadItem
import dev.streamforge.core.model.Episode
import dev.streamforge.core.model.PlaybackProgress
import dev.streamforge.core.model.TitleDetails
import dev.streamforge.core.model.TitleSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the primary button does: start, resume, or continue a series at the right episode. */
data class PlayAction(val contentId: String, val label: String, val startPositionMs: Long?)

data class DetailsUiState(
    val loading: Boolean = true,
    val details: TitleDetails? = null,
    val unavailable: Boolean = false,
    val error: String? = null,
    val inWatchlist: Boolean = false,
    val selectedSeason: Int = 1,
    val progress: Map<String, PlaybackProgress> = emptyMap(),
    val related: List<TitleSummary> = emptyList(),
    val downloads: Map<String, DownloadItem> = emptyMap(),
    val playAction: PlayAction? = null,
    val message: String? = null,
) {
    val seasonEpisodes: List<Episode> get() = details?.seasons?.firstOrNull { it.number == selectedSeason }?.episodes.orEmpty()
}

@HiltViewModel(assistedFactory = DetailsViewModel.Factory::class)
class DetailsViewModel @AssistedInject constructor(
    @Assisted private val titleId: String,
    private val catalog: CatalogRepository,
    private val profiles: ProfileRepository,
    private val watchlist: WatchlistRepository,
    private val progressRepo: PlaybackProgressRepository,
    private val downloadRepo: DownloadRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    @AssistedFactory interface Factory {
        fun create(titleId: String): DetailsViewModel
    }

    private val local = MutableStateFlow(LocalState())

    private data class LocalState(val loading: Boolean = true, val error: DomainError? = null, val season: Int? = null, val message: String? = null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<DetailsUiState> = profiles.activeProfile.filterNotNull().flatMapLatest { profile ->
        combine(
            catalog.title(titleId, profile.maxMaturityRank),
            watchlist.isInWatchlist(profile.id, titleId),
            progressRepo.progressForTitle(profile.id, titleId).map { l -> l.associateBy { it.contentId } },
            combine(catalog.related(titleId, profile.maxMaturityRank), downloadRepo.downloads.map { l -> l.associateBy { it.contentId } }, ::Pair),
            local,
        ) { details, inList, progress, (related, downloads), loc ->
            val season = loc.season ?: progress.values.maxByOrNull { it.updatedAtEpochMs }
                ?.let { p -> details?.seasons?.firstOrNull { s -> s.episodes.any { it.id == p.contentId } }?.number } ?: 1
            DetailsUiState(
                loading = loc.loading && details == null,
                details = details,
                unavailable = loc.error is DomainError.Forbidden || loc.error == DomainError.NotFound,
                error = loc.error?.takeIf { details == null && it !is DomainError.Forbidden && it != DomainError.NotFound }?.let { "Couldn't load this title. Check your connection." },
                inWatchlist = inList,
                selectedSeason = season,
                progress = progress,
                related = related,
                downloads = downloads,
                playAction = details?.let { playActionFor(it, progress) },
                message = loc.message,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailsUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val profile = profiles.activeProfile.filterNotNull().first()
            local.update { it.copy(loading = true) }
            val r = catalog.refreshTitle(titleId, profile.maxMaturityRank)
            local.update { it.copy(loading = false, error = (r as? DataResult.Failure)?.error) }
        }
    }

    fun selectSeason(n: Int) = local.update { it.copy(season = n) }

    fun toggleWatchlist() = viewModelScope.launch {
        val profile = profiles.activeProfile.filterNotNull().first()
        watchlist.setInWatchlist(profile.id, titleId, !state.value.inWatchlist)
    }

    fun download(contentId: String) = viewModelScope.launch {
        val profile = profiles.activeProfile.filterNotNull().first()
        val quality = settings.settings.first().defaultDownloadQuality
        val r = downloadRepo.start(contentId, profile.id, quality)
        if (r is DataResult.Failure) {
            local.update {
                it.copy(
                    message = when (val e = r.error) {
                        is DomainError.Forbidden -> e.reason ?: "This title can't be downloaded."
                        DomainError.Offline -> "Connect to the internet to start a download."
                        is DomainError.Validation -> e.message
                        else -> "Couldn't start the download."
                    },
                )
            }
        }
    }

    fun consumeMessage() = local.update { it.copy(message = null) }

    companion object {
        /** Resume rule: in-progress movie → resume; series → latest in-progress episode, else next unwatched, else S1E1. */
        fun playActionFor(d: TitleDetails, progress: Map<String, PlaybackProgress>): PlayAction {
            if (!d.isSeries) {
                val p = progress[d.id]
                return if (p != null && !p.completed && p.positionMs > 0) PlayAction(d.id, "Resume", p.positionMs) else PlayAction(d.id, "Play", null)
            }
            val episodes = d.seasons.flatMap { it.episodes }
            if (episodes.isEmpty()) return PlayAction(d.id, "Play", null)
            val latest = progress.values.filter { p -> episodes.any { it.id == p.contentId } }.maxByOrNull { it.updatedAtEpochMs }
                ?: return PlayAction(episodes.first().id, "Play S1:E1", null)
            val idx = episodes.indexOfFirst { it.id == latest.contentId }
            val ep = episodes[idx]
            return if (!latest.completed) {
                PlayAction(ep.id, "Resume S${ep.seasonNumber}:E${ep.number}", latest.positionMs)
            } else {
                episodes.getOrNull(idx + 1)?.let { PlayAction(it.id, "Play S${it.seasonNumber}:E${it.number}", null) }
                    ?: PlayAction(episodes.first().id, "Watch again", null)
            }
        }
    }
}
