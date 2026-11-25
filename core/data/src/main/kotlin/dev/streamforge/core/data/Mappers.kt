package dev.streamforge.core.data

import dev.streamforge.core.database.entity.EpisodeEntity
import dev.streamforge.core.database.entity.ProfileEntity
import dev.streamforge.core.database.entity.TitleEntity
import dev.streamforge.core.model.Artwork
import dev.streamforge.core.model.ContentType
import dev.streamforge.core.model.DrmScheme
import dev.streamforge.core.model.DrmSpec
import dev.streamforge.core.model.Episode
import dev.streamforge.core.model.Genre
import dev.streamforge.core.model.MaturityRating
import dev.streamforge.core.model.OfflineEntitlement
import dev.streamforge.core.model.PlaybackMarkers
import dev.streamforge.core.model.PlaybackSpec
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.model.Season
import dev.streamforge.core.model.SideloadedSubtitle
import dev.streamforge.core.model.StreamFormat
import dev.streamforge.core.model.TitleDetails
import dev.streamforge.core.model.TitleSummary
import dev.streamforge.core.network.dto.PlaybackDto
import dev.streamforge.core.network.dto.ProfileDto
import dev.streamforge.core.network.dto.TitleDetailsDto
import dev.streamforge.core.network.dto.TitleSummaryDto

internal fun TitleSummaryDto.toEntity(now: Long) = TitleEntity(
    id = id, type = type, name = name, year = year, maturityLabel = maturityLabel, maturityRank = maturityRank,
    posterUrl = posterUrl, backdropUrl = backdropUrl, genreIds = genreIds.joinToString(","), runtimeMinutes = runtimeMinutes,
    synopsis = null, cast = null, attribution = null, detailsFetchedAt = null, updatedAt = now,
)

internal fun TitleDetailsDto.toEntity(now: Long) = summary.toEntity(now).copy(
    synopsis = synopsis,
    cast = cast.joinToString("\u001F"),
    attribution = attribution,
    detailsFetchedAt = now,
)

internal fun TitleDetailsDto.toEpisodeEntities(): List<EpisodeEntity> = seasons.flatMap { s ->
    s.episodes.map { e ->
        EpisodeEntity(e.id, summary.id, s.number, s.name, e.number, e.name, e.synopsis, e.runtimeMinutes, e.stillUrl)
    }
}

internal fun TitleEntity.toSummary() = TitleSummary(
    id = id,
    type = runCatching { ContentType.valueOf(type) }.getOrDefault(ContentType.MOVIE),
    name = name,
    year = year,
    maturity = MaturityRating(maturityLabel, maturityRank),
    artwork = Artwork(posterUrl, backdropUrl),
    genreIds = genreIds.split(',').filter { it.isNotBlank() },
    runtimeMinutes = runtimeMinutes,
)

internal fun TitleEntity.toDetails(episodes: List<EpisodeEntity>, genreNames: Map<String, String>) = TitleDetails(
    summary = toSummary(),
    synopsis = synopsis.orEmpty(),
    genres = genreIds.split(',').filter { it.isNotBlank() }.map { Genre(it, genreNames[it] ?: it) },
    cast = cast?.split('\u001F')?.filter { it.isNotBlank() }.orEmpty(),
    seasons = episodes.groupBy { it.seasonNumber }.toSortedMap().map { (n, eps) ->
        Season(n, eps.first().seasonName, eps.map { Episode(it.id, it.titleId, it.seasonNumber, it.number, it.name, it.synopsis, it.runtimeMinutes, it.stillUrl) })
    },
    attribution = attribution,
)

internal fun ProfileDto.toEntity(position: Int) = ProfileEntity(
    id = id, name = name, avatarSeed = avatarSeed, isKids = isKids, maxMaturityRank = maxMaturityRank,
    audioLanguage = null, subtitleLanguage = null, subtitlesEnabled = false, autoplayNext = true,
    cellularDataSaver = true, position = position,
)

internal fun ProfileEntity.toModel() = Profile(
    id = id,
    name = name,
    avatarSeed = avatarSeed,
    isKids = isKids,
    maxMaturityRank = maxMaturityRank,
    preferences = ProfilePreferences(audioLanguage, subtitleLanguage, subtitlesEnabled, autoplayNext, cellularDataSaver),
)

internal fun Profile.toDto() = ProfileDto(id, name, avatarSeed, isKids, maxMaturityRank)

fun PlaybackDto.toSpec() = PlaybackSpec(
    contentId = contentId,
    titleId = titleId,
    title = title,
    subtitle = subtitle,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    format = runCatching { StreamFormat.valueOf(format) }.getOrDefault(StreamFormat.HLS),
    drm = DrmSpec(
        scheme = runCatching { DrmScheme.valueOf(drm.scheme) }.getOrDefault(DrmScheme.NONE),
        licenseUrl = drm.licenseUrl,
        licenseHeaders = drm.licenseHeaders,
        clearKeys = drm.clearKeys,
        multiSession = drm.multiSession,
    ),
    sideloadedSubtitles = subtitles.map { SideloadedSubtitle(it.url, it.language, it.label, it.mimeType) },
    markers = PlaybackMarkers(markers.introStartMs, markers.introEndMs, markers.creditsStartMs),
    nextContentId = nextContentId,
    offline = OfflineEntitlement(offline.allowed, offline.storageDays, offline.playbackWindowHours),
    streamLabel = streamLabel,
    isDemoStream = isDemoStream,
)
