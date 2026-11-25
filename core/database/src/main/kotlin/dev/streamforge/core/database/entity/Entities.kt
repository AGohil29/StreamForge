package dev.streamforge.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "title")
data class TitleEntity(
    @PrimaryKey val id: String,
    val type: String,
    val name: String,
    val year: Int,
    val maturityLabel: String,
    val maturityRank: Int,
    val posterUrl: String,
    val backdropUrl: String,
    /** Comma-separated genre ids; queried via the title_genre join table, stored here for cheap mapping. */
    val genreIds: String,
    val runtimeMinutes: Int?,
    val synopsis: String?,
    val cast: String?,
    val attribution: String?,
    val detailsFetchedAt: Long?,
    val updatedAt: Long,
)

@Entity(tableName = "genre")
data class GenreEntity(@PrimaryKey val id: String, val name: String, val position: Int)

@Entity(tableName = "title_genre", primaryKeys = ["titleId", "genreId"], indices = [Index("genreId")])
data class TitleGenreEntity(val titleId: String, val genreId: String)

@Entity(tableName = "episode", indices = [Index("titleId")])
data class EpisodeEntity(
    @PrimaryKey val id: String,
    val titleId: String,
    val seasonNumber: Int,
    val seasonName: String,
    val number: Int,
    val name: String,
    val synopsis: String,
    val runtimeMinutes: Int,
    val stillUrl: String,
)

@Entity(tableName = "rail", primaryKeys = ["profileId", "id"])
data class RailEntity(
    val profileId: String,
    val id: String,
    val label: String,
    val type: String,
    val position: Int,
    val fetchedAt: Long,
)

@Entity(tableName = "rail_item", primaryKeys = ["profileId", "railId", "position"], indices = [Index("titleId")])
data class RailItemEntity(val profileId: String, val railId: String, val position: Int, val titleId: String)

@Entity(tableName = "home_meta")
data class HomeMetaEntity(@PrimaryKey val profileId: String, val featuredTitleId: String?, val fetchedAt: Long)

@Entity(tableName = "related", primaryKeys = ["titleId", "position"])
data class RelatedEntity(val titleId: String, val position: Int, val relatedId: String)

@Entity(tableName = "search_result", primaryKeys = ["queryKey", "position"], indices = [Index("titleId")])
data class SearchResultEntity(val queryKey: String, val position: Int, val titleId: String)

@Entity(tableName = "search_remote_key")
data class SearchRemoteKeyEntity(@PrimaryKey val queryKey: String, val nextCursor: String?, val fetchedAt: Long)

@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val avatarSeed: Int,
    val isKids: Boolean,
    val maxMaturityRank: Int,
    val audioLanguage: String?,
    val subtitleLanguage: String?,
    val subtitlesEnabled: Boolean,
    val autoplayNext: Boolean,
    val cellularDataSaver: Boolean,
    val position: Int,
)

enum class SyncState { SYNCED, PENDING_UPSERT, PENDING_DELETE }

@Entity(tableName = "watchlist", primaryKeys = ["profileId", "titleId"])
data class WatchlistEntity(
    val profileId: String,
    val titleId: String,
    val addedAt: Long,
    val syncState: SyncState,
)

@Entity(tableName = "playback_progress", primaryKeys = ["profileId", "contentId"], indices = [Index("profileId", "updatedAt")])
data class PlaybackProgressEntity(
    val profileId: String,
    val contentId: String,
    val titleId: String,
    /** "S1:E3 · Name" for episodes; null for movies. */
    val episodeLabel: String?,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAt: Long,
    val syncState: SyncState,
)

/** Business metadata for downloads. Media3's DownloadIndex remains the source of truth for bytes/state. */
@Entity(tableName = "download")
data class DownloadEntity(
    @PrimaryKey val contentId: String,
    val profileId: String,
    val titleId: String,
    val title: String,
    val subtitle: String?,
    val artworkUrl: String,
    val quality: String,
    val requestedAt: Long,
    val storageExpiresAt: Long,
    val playbackWindowHours: Int,
    val firstPlayedAt: Long?,
    val drmKeySetId: ByteArray?,
    val licenseExpiresAt: Long?,
    /** Playback spec captured at download time so offline playback needs no network. */
    val playbackSpecJson: String,
)

@Entity(tableName = "qoe_session")
data class QoeSessionEntity(
    @PrimaryKey val sessionId: String,
    val contentId: String,
    val startedAt: Long,
    val contextJson: String,
    /** Serialized QoeSummary, computed when the session ends. Null while in progress. */
    val summaryJson: String?,
    val isEmulator: Boolean,
    val faultInjection: Boolean,
)

@Entity(tableName = "qoe_event", primaryKeys = ["sessionId", "seq"])
data class QoeEventEntity(val sessionId: String, val seq: Int, val atMs: Long, val payloadJson: String)

@Entity(tableName = "analytics_outbox")
data class AnalyticsOutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val payloadJson: String,
    val createdAt: Long,
    val attempts: Int = 0,
)
