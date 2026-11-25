package dev.streamforge.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---- Auth ----
@Serializable data class LoginRequestDto(val email: String, val password: String)

@Serializable data class RefreshRequestDto(@SerialName("refresh_token") val refreshToken: String)

@Serializable data class LogoutRequestDto(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class TokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresInSeconds: Long,
    val account: AccountDto,
)

@Serializable data class AccountDto(val id: String, val email: String, @SerialName("display_name") val displayName: String)

// ---- Profiles ----
@Serializable
data class ProfileDto(
    val id: String,
    val name: String,
    @SerialName("avatar_seed") val avatarSeed: Int,
    @SerialName("is_kids") val isKids: Boolean,
    @SerialName("max_maturity_rank") val maxMaturityRank: Int,
)

@Serializable data class CreateProfileDto(val name: String, @SerialName("is_kids") val isKids: Boolean)

// ---- Catalog ----
@Serializable
data class TitleSummaryDto(
    val id: String,
    val type: String,
    val name: String,
    val year: Int,
    @SerialName("maturity_label") val maturityLabel: String,
    @SerialName("maturity_rank") val maturityRank: Int,
    @SerialName("poster_url") val posterUrl: String,
    @SerialName("backdrop_url") val backdropUrl: String,
    @SerialName("genre_ids") val genreIds: List<String>,
    @SerialName("runtime_minutes") val runtimeMinutes: Int? = null,
)

@Serializable data class GenreDto(val id: String, val name: String)

@Serializable
data class EpisodeDto(
    val id: String,
    val number: Int,
    val name: String,
    val synopsis: String,
    @SerialName("runtime_minutes") val runtimeMinutes: Int,
    @SerialName("still_url") val stillUrl: String,
)

@Serializable data class SeasonDto(val number: Int, val name: String, val episodes: List<EpisodeDto>)

@Serializable
data class TitleDetailsDto(
    val summary: TitleSummaryDto,
    val synopsis: String,
    val cast: List<String>,
    val seasons: List<SeasonDto> = emptyList(),
    val attribution: String? = null,
)

@Serializable
data class RailDto(val id: String, val label: String, val type: String, val items: List<TitleSummaryDto>)

@Serializable
data class HomeDto(val featured: TitleSummaryDto?, val rails: List<RailDto>)

@Serializable
data class PageDto<T>(val items: List<T>, @SerialName("next_cursor") val nextCursor: String?)

// ---- Playback ----
@Serializable
data class DrmDto(
    val scheme: String,
    @SerialName("license_url") val licenseUrl: String? = null,
    @SerialName("license_headers") val licenseHeaders: Map<String, String> = emptyMap(),
    @SerialName("clear_keys") val clearKeys: Map<String, String> = emptyMap(),
    @SerialName("multi_session") val multiSession: Boolean = false,
)

@Serializable data class SubtitleDto(val url: String, val language: String, val label: String, @SerialName("mime_type") val mimeType: String)

@Serializable
data class MarkersDto(
    @SerialName("intro_start_ms") val introStartMs: Long? = null,
    @SerialName("intro_end_ms") val introEndMs: Long? = null,
    @SerialName("credits_start_ms") val creditsStartMs: Long? = null,
)

@Serializable
data class OfflineDto(
    val allowed: Boolean,
    @SerialName("storage_days") val storageDays: Int = 30,
    @SerialName("playback_window_hours") val playbackWindowHours: Int = 48,
)

@Serializable
data class PlaybackDto(
    @SerialName("content_id") val contentId: String,
    @SerialName("title_id") val titleId: String,
    val title: String,
    val subtitle: String? = null,
    @SerialName("artwork_url") val artworkUrl: String,
    @SerialName("stream_url") val streamUrl: String,
    val format: String,
    val drm: DrmDto,
    val subtitles: List<SubtitleDto> = emptyList(),
    val markers: MarkersDto = MarkersDto(),
    @SerialName("next_content_id") val nextContentId: String? = null,
    val offline: OfflineDto,
    @SerialName("stream_label") val streamLabel: String,
    @SerialName("is_demo_stream") val isDemoStream: Boolean,
)

@Serializable
data class ProgressDto(
    @SerialName("title_id") val titleId: String,
    @SerialName("position_ms") val positionMs: Long,
    @SerialName("duration_ms") val durationMs: Long,
    val completed: Boolean,
    @SerialName("updated_at") val updatedAtEpochMs: Long,
)

@Serializable data class DownloadAuthorizationDto(val allowed: Boolean, val reason: String? = null)

@Serializable data class AnalyticsBatchDto(val sessions: List<String>)

// ---- Errors ----
@Serializable data class ApiErrorDto(val error: ApiErrorBodyDto)

@Serializable
data class ApiErrorBodyDto(
    val code: String,
    val message: String,
    val retryable: Boolean = false,
    @SerialName("trace_id") val traceId: String? = null,
    @SerialName("retry_after") val retryAfterSeconds: Long? = null,
)
