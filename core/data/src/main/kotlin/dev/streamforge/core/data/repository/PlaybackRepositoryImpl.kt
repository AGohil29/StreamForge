package dev.streamforge.core.data.repository

import dev.streamforge.core.data.toSpec
import dev.streamforge.core.database.dao.DownloadDao
import dev.streamforge.core.domain.repository.PlaybackRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.DomainError
import dev.streamforge.core.model.PlaybackSpec
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.apiCall
import dev.streamforge.core.network.dto.PlaybackDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/**
 * Resolves a content id to a playable spec. Downloaded content resolves from the spec captured at
 * download time, so offline playback never needs the network; everything else asks the entitlement API.
 */
@Singleton
class PlaybackRepositoryImpl @Inject constructor(
    private val api: StreamForgeApi,
    private val downloads: DownloadDao,
    private val json: Json,
) : PlaybackRepository {
    override suspend fun resolve(contentId: String, profileId: String): DataResult<PlaybackSpec> {
        val online = apiCall { api.playback(contentId, profileId) }
        if (online is DataResult.Success) return DataResult.Success(online.value.toSpec())
        val failure = (online as DataResult.Failure).error
        // Fall back to the downloaded spec only for transport failures, never for entitlement errors.
        if (failure == DomainError.Offline || failure == DomainError.Timeout) {
            downloads.get(contentId)?.let { entity ->
                return DataResult.Success(json.decodeFromString(PlaybackDto.serializer(), entity.playbackSpecJson).toSpec())
            }
        }
        return online
    }
}
