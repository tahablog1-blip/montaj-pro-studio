package com.montajpro.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.montajpro.core.coach.CoachProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The user's own keys for the online AI services. Each is kept on the phone only, locked with a
 * key held by Android's keystore, and is never shown again once saved.
 */
@Singleton
class CoachKeys @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun has(provider: CoachProvider): Boolean = prefs.contains(name(provider))

    /** The saved key, or null when there is none or it can no longer be unlocked. */
    fun get(provider: CoachProvider): String? {
        val stored = prefs.getString(name(provider), null) ?: return null
        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV))
            String(cipher.doFinal(bytes, IV, bytes.size - IV), Charsets.UTF_8)
        }.getOrElse {
            remove(provider)
            null
        }
    }

    fun save(provider: CoachProvider, key: String) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val sealed = cipher.iv + cipher.doFinal(key.trim().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(name(provider), Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    fun remove(provider: CoachProvider) {
        prefs.edit().remove(name(provider)).apply()
    }

    /** The service last used, so the panel opens on it. */
    var lastProvider: CoachProvider
        get() = runCatching { CoachProvider.valueOf(prefs.getString(LAST, null) ?: "") }.getOrDefault(CoachProvider.GEMINI)
        set(value) = prefs.edit().putString(LAST, value.name).apply()

    private fun name(provider: CoachProvider) = "key_${provider.name.lowercase()}"

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS = "coach_keys"
        const val LAST = "last_provider"
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "montaj_coach_keys"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
