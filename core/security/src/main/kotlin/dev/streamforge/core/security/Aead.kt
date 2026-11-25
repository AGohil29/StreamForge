package dev.streamforge.core.security

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager

/** Symmetric authenticated encryption used for small secrets (tokens). */
interface SecretCipher {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray
}

/**
 * Tink AES-256-GCM keyset, itself wrapped by a non-exportable Android Keystore master key.
 * The keyset preferences file and the token file are excluded from backup: the Keystore key is
 * device-bound, so a restored ciphertext could never be decrypted anyway.
 */
class TinkSecretCipher(context: Context) : SecretCipher {
    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray = aead.encrypt(plaintext, associatedData)

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray = aead.decrypt(ciphertext, associatedData)

    companion object {
        const val KEYSET_PREFS = "sf_secure_keyset"
        private const val KEYSET_NAME = "sf_token_keyset"
        private const val MASTER_KEY_URI = "android-keystore://sf_token_master_key"
    }
}
