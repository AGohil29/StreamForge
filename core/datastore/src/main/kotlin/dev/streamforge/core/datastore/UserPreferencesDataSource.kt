package dev.streamforge.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.domain.repository.AppSettings
import dev.streamforge.core.model.DownloadQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPrefs: DataStore<Preferences> by preferencesDataStore(name = "sf_user_prefs")

/** Non-secret app preferences. Secrets live in core:security's encrypted store. */
@Singleton
class UserPreferencesDataSource @Inject constructor(private val dataStore: DataStore<Preferences>) {

    val activeProfileId: Flow<String?> = dataStore.data.map { it[ACTIVE_PROFILE] }

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            downloadOnWifiOnly = prefs[WIFI_ONLY] ?: true,
            defaultDownloadQuality = prefs[DL_QUALITY]?.let { runCatching { DownloadQuality.valueOf(it) }.getOrNull() }
                ?: DownloadQuality.STANDARD,
        )
    }

    val recentSearches: Flow<List<String>> = dataStore.data.map { prefs ->
        prefs[RECENT_SEARCHES]?.split('\u001F')?.filter { it.isNotBlank() } ?: emptyList()
    }

    suspend fun setActiveProfile(id: String?) {
        dataStore.edit { if (id == null) it.remove(ACTIVE_PROFILE) else it[ACTIVE_PROFILE] = id }
    }

    suspend fun setWifiOnly(value: Boolean) = dataStore.edit { it[WIFI_ONLY] = value }

    suspend fun setDownloadQuality(value: DownloadQuality) = dataStore.edit { it[DL_QUALITY] = value.name }

    suspend fun addRecentSearch(query: String) {
        val q = query.trim().take(80)
        if (q.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[RECENT_SEARCHES]?.split('\u001F').orEmpty().filter { it.isNotBlank() && !it.equals(q, true) }
            prefs[RECENT_SEARCHES] = (listOf(q) + current).take(8).joinToString("\u001F")
        }
    }

    suspend fun clearUserScoped() = dataStore.edit {
        it.remove(ACTIVE_PROFILE)
        it.remove(RECENT_SEARCHES)
    }

    private companion object {
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile_id")
        val WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val DL_QUALITY = stringPreferencesKey("download_quality")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides @Singleton
    fun userPrefs(@ApplicationContext context: Context): DataStore<Preferences> = context.userPrefs
}
