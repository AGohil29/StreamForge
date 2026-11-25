package dev.streamforge.core.testing

import dev.streamforge.core.model.Artwork
import dev.streamforge.core.model.ContentType
import dev.streamforge.core.model.Episode
import dev.streamforge.core.model.Genre
import dev.streamforge.core.model.MaturityRating
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.model.Season
import dev.streamforge.core.model.TitleDetails
import dev.streamforge.core.model.TitleSummary

/** Deterministic fixtures shared by unit and UI tests. */
object TestData {
    fun title(id: String, rank: Int = 2, type: ContentType = ContentType.MOVIE, name: String = id.replaceFirstChar { it.uppercase() }) = TitleSummary(
        id = id,
        type = type,
        name = name,
        year = 2024,
        maturity = MaturityRating.fromRank(rank),
        artwork = Artwork("https://cdn.test/p/$id.jpg", "https://cdn.test/b/$id.jpg"),
        genreIds = listOf("drama"),
        runtimeMinutes = 100,
    )

    val adult = Profile("p-1", "Alex", 3, isKids = false, maxMaturityRank = 4, preferences = ProfilePreferences())
    val kids = Profile("p-2", "Kids", 7, isKids = true, maxMaturityRank = 1, preferences = ProfilePreferences())

    fun series(id: String, seasons: Int = 2, episodes: Int = 3) = TitleDetails(
        summary = title(id, type = ContentType.SERIES),
        synopsis = "A test series.",
        genres = listOf(Genre("drama", "Drama")),
        cast = listOf("Ada"),
        seasons = (1..seasons).map { s ->
            Season(s, "Season $s", (1..episodes).map { e -> Episode("$id-s${s}e$e", id, s, e, "Ep $e", "", 30, "https://cdn.test/s/$id-$s-$e.jpg") })
        },
        attribution = null,
    )

    fun movieDetails(id: String) = TitleDetails(title(id), "A test movie.", listOf(Genre("drama", "Drama")), listOf("Ada"), emptyList(), null)
}
