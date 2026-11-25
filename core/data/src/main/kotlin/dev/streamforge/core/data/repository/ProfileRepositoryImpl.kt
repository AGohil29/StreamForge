package dev.streamforge.core.data.repository

import dev.streamforge.core.data.toDto
import dev.streamforge.core.data.toEntity
import dev.streamforge.core.data.toModel
import dev.streamforge.core.database.dao.ProfileDao
import dev.streamforge.core.datastore.UserPreferencesDataSource
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.model.DataResult
import dev.streamforge.core.model.Profile
import dev.streamforge.core.model.ProfilePreferences
import dev.streamforge.core.model.map
import dev.streamforge.core.network.StreamForgeApi
import dev.streamforge.core.network.apiCall
import dev.streamforge.core.network.dto.CreateProfileDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val api: StreamForgeApi,
    private val dao: ProfileDao,
    private val prefs: UserPreferencesDataSource,
) : ProfileRepository {

    override val profiles: Flow<List<Profile>> = dao.observeProfiles().map { list -> list.map { it.toModel() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val activeProfile: Flow<Profile?> = prefs.activeProfileId
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else dao.observeProfile(id).map { it?.toModel() } }
        .distinctUntilChanged()

    override suspend fun refresh(): DataResult<Unit> = apiCall { api.profiles() }.map { list ->
        dao.replaceAll(list.mapIndexed { i, dto -> dto.toEntity(i) })
    }

    override suspend fun select(profileId: String) = prefs.setActiveProfile(profileId)

    override suspend fun create(name: String, isKids: Boolean): DataResult<Profile> =
        apiCall { api.createProfile(CreateProfileDto(name.trim(), isKids)) }.map { dto ->
            val position = (dao.profile(dto.id)?.position) ?: Int.MAX_VALUE / 2
            dto.toEntity(position).also { dao.upsert(it) }.toModel()
        }.also { if (it is DataResult.Success) refresh() }

    override suspend fun update(profile: Profile): DataResult<Profile> =
        apiCall { api.updateProfile(profile.id, profile.toDto()) }.map { dto ->
            val existing = dao.profile(dto.id)
            val entity = dto.toEntity(existing?.position ?: 0).let { e ->
                existing?.let { old ->
                    e.copy(
                        audioLanguage = old.audioLanguage, subtitleLanguage = old.subtitleLanguage, subtitlesEnabled = old.subtitlesEnabled,
                        autoplayNext = old.autoplayNext, cellularDataSaver = old.cellularDataSaver,
                    )
                } ?: e
            }
            dao.upsert(entity)
            entity.toModel()
        }

    /** Playback preferences are device-local in this version (documented in DATA_FLOW.md). */
    override suspend fun updatePreferences(profileId: String, preferences: ProfilePreferences) {
        val existing = dao.profile(profileId) ?: return
        dao.upsert(
            existing.copy(
                audioLanguage = preferences.audioLanguage,
                subtitleLanguage = preferences.subtitleLanguage,
                subtitlesEnabled = preferences.subtitlesEnabled,
                autoplayNext = preferences.autoplayNext,
                cellularDataSaver = preferences.cellularDataSaver,
            ),
        )
    }

    override suspend fun delete(profileId: String): DataResult<Unit> = apiCall { api.deleteProfile(profileId) }.map {
        dao.delete(profileId)
    }
}
