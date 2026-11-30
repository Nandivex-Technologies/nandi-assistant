package com.nandi.assistant.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the Gemini API key the client pastes into the app. The key is encrypted with an AES-GCM key that
 * lives in the Android Keystore, so the stored value is useless off the device. It is never logged.
 * Reads fail soft: a broken Keystore (some OEM builds, restored backups) behaves like "no key saved".
 */
@Singleton
class ApiKeyStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _hasKey = MutableStateFlow(readKey() != null)

    /** True when a usable key is saved; the UI shows the "add your key" state when false. */
    val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

    fun getKey(): String? = readKey()

    /** Returns false if the key could not be encrypted and saved. */
    fun setKey(key: String): Boolean {
        val clean = ApiKeyFormat.clean(key) ?: return false
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + SEPARATOR +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            val saved = prefs.edit().putString(PREF_KEY, packed).commit()
            _hasKey.value = saved
            saved
        } catch (e: Exception) {
            Log.e(TAG, "Could not save the API key (${e.javaClass.simpleName})")
            false
        }
    }

    fun clearKey() {
        prefs.edit().remove(PREF_KEY).commit()
        _hasKey.value = false
    }

    private fun readKey(): String? {
        val packed = prefs.getString(PREF_KEY, null) ?: return null
        return try {
            val (ivText, dataText) = packed.split(SEPARATOR, limit = 2)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(GCM_TAG_BITS, Base64.decode(ivText, Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(dataText, Base64.NO_WRAP)), Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the saved API key (${e.javaClass.simpleName})")
            null
        }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "ApiKeyStore"
        const val PREFS_NAME = "nandi_secure_prefs"
        const val PREF_KEY = "gemini_api_key"
        const val KEY_ALIAS = "nandi_api_key_aes"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val SEPARATOR = ":"
    }
}

/**
 * Cleans a pasted key. Chat apps and web pages often add invisible characters (zero-width spaces, a byte-order mark) that
 * look fine but make the HTTP header illegal, so the key is stripped of them and must then look like a Google API key.
 */
object ApiKeyFormat {
    // Anything that is not a plain key character: whitespace, line breaks, zero-width/format characters, quotes, etc.
    // A dot is part of newer keys (AQ.xxxx), so it is kept.
    private val stray = Regex("[^A-Za-z0-9_.\\-]")
    private val googleKey = Regex("AIza[A-Za-z0-9_\\-]{35}")
    private val shape = Regex("[A-Za-z0-9_.\\-]{20,}")

    /**
     * The key without stray characters, or null when what was pasted cannot be a key. Pastes often carry a trailing
     * newline, quotes, a "key=" prefix or invisible characters, so a Google-style key is pulled out of whatever was pasted.
     */
    fun clean(typed: String): String? {
        val compact = typed.replace(stray, "")
        googleKey.find(compact)?.let { return it.value }
        return compact.takeIf { shape.matches(it) }
    }
}
