package dev.streamforge.core.security

import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.streamforge.core.common.Dispatcher
import dev.streamforge.core.common.SfDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject

class EncryptedTokenStore @Inject constructor(
    @SessionDataStore private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
    @Dispatcher(SfDispatcher.IO) private val io: CoroutineDispatcher,
) : TokenStore {

    @Volatile private var cache: CacheEntry? = null

    private data class CacheEntry(val tokens: SessionTokens?)

    override val tokens: Flow<SessionTokens?> = dataStore.data.map { prefs -> decode(prefs[KEY]) }

    override suspend fun current(): SessionTokens? {
        cache?.let { return it.tokens }
        return withContext(io) { tokens.first() }.also { cache = CacheEntry(it) }
    }

    override suspend fun save(tokens: SessionTokens) {
        val payload = Json.encodeToString(SessionTokens.serializer(), tokens).encodeToByteArray()
        val sealed = withContext(io) { cipher.encrypt(payload, AAD) }
        dataStore.edit { it[KEY] = Base64.encodeToString(sealed, Base64.NO_WRAP) }
        cache = CacheEntry(tokens)
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(KEY) }
        cache = CacheEntry(null)
    }

    private fun decode(value: String?): SessionTokens? {
        if (value == null) return null
        return try {
            val plain = cipher.decrypt(Base64.decode(value, Base64.NO_WRAP), AAD)
            Json.decodeFromString(SessionTokens.serializer(), plain.decodeToString())
        } catch (e: java.security.GeneralSecurityException) {
            // Key invalidated (e.g. restore onto a new device): treat as signed out, never crash.
            Timber.w("Session could not be decrypted; treating as signed out (${e.javaClass.simpleName})")
            null
        } catch (e: IllegalArgumentException) {
            Timber.w("Session payload corrupt; treating as signed out")
            null
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("session_v1")
        val AAD = "streamforge.session.v1".encodeToByteArray()
    }
}
