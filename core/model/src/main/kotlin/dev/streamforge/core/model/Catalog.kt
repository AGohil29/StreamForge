package dev.streamforge.core.model

enum class ContentType { MOVIE, SERIES }

/** Ordered maturity scale. Kids profiles are capped at [KIDS_MAX_RANK]. */
data class MaturityRating(val label: String, val rank: Int) {
    companion object {
        const val KIDS_MAX_RANK = 1
        const val ADULT_MAX_RANK = 4
        val ALL = listOf(
            MaturityRating("U", 0),
            MaturityRating("7+", 1),
            MaturityRating("13+", 2),
            MaturityRating("16+", 3),
            MaturityRating("18+", 4),
        )
        fun fromRank(rank: Int): MaturityRating = ALL.firstOrNull { it.rank == rank } ?: ALL.last()
    }
}

data class Genre(val id: String, val name: String)

data class Artwork(val posterUrl: String, val backdropUrl: String)

/** Lightweight representation used in rails, grids and search results. */
data class TitleSummary(
    val id: String,
    val type: ContentType,
    val name: String,
    val year: Int,
    val maturity: MaturityRating,
    val artwork: Artwork,
    val genreIds: List<String>,
    val runtimeMinutes: Int?,
)

data class PlaybackMarkers(
    val introStartMs: Long? = null,
    val introEndMs: Long? = null,
    val creditsStartMs: Long? = null,
)

data class Episode(
    val id: String,
    val titleId: String,
    val seasonNumber: Int,
    val number: Int,
    val name: String,
    val synopsis: String,
    val runtimeMinutes: Int,
    val stillUrl: String,
)

data class Season(val number: Int, val name: String, val episodes: List<Episode>)

data class TitleDetails(
    val summary: TitleSummary,
    val synopsis: String,
    val genres: List<Genre>,
    val cast: List<String>,
    val seasons: List<Season>,
    /** Credit line for openly licensed content (e.g. Blender Foundation, CC BY). */
    val attribution: String?,
) {
    val id: String get() = summary.id
    val isSeries: Boolean get() = summary.type == ContentType.SERIES
}

enum class RailType { CONTINUE_WATCHING, TRENDING, POPULAR_SERIES, RECOMMENDED, GENRE, WATCHLIST }

data class Rail(
    val id: String,
    val label: String,
    val type: RailType,
    val items: List<TitleSummary>,
)

data class ContinueWatchingItem(
    val contentId: String,
    val title: TitleSummary,
    /** e.g. "S1:E3 · The Signal" for episodes, null for movies. */
    val episodeLabel: String?,
    val positionMs: Long,
    val durationMs: Long,
) {
    val progress: Float get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

data class HomeFeed(
    val featured: TitleSummary?,
    val continueWatching: List<ContinueWatchingItem>,
    val rails: List<Rail>,
    val isStale: Boolean,
)

data class SearchQuery(
    val text: String,
    val type: ContentType? = null,
    val genreId: String? = null,
) {
    /** Stable key used to cache result pages per query/filter combination. */
    val cacheKey: String get() = "${text.trim().lowercase()}|${type?.name.orEmpty()}|${genreId.orEmpty()}"
}
