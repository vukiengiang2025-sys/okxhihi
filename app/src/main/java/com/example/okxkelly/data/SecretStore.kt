package com.example.okxkelly.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.IOException
import java.security.GeneralSecurityException

private const val GEMINI_KEY = "gemini_api_key"

/** Encrypted storage for the optional Gemini key. A broken device keystore disables it instead of crashing the app. */
class SecretStore(private val context: Context) {
    private val prefs: SharedPreferences? by lazy {
        try {
            EncryptedSharedPreferences.create(
                context,
                "okx_kelly_secure_prefs",
                MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            ).also(::migrate)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    fun geminiKey(): String = prefs?.getString(GEMINI_KEY, null).orEmpty()

    /** Returns false when the key could not be stored. */
    fun saveGeminiKey(key: String): Boolean = prefs?.edit()?.putString(GEMINI_KEY, key)?.commit() == true

    private fun migrate(secure: SharedPreferences) {
        val legacy = context.getSharedPreferences("okx_kelly_prefs", Context.MODE_PRIVATE)
        val legacyKey = legacy.getString(GEMINI_KEY, null)
        val migrated = legacyKey.isNullOrBlank() || !secure.getString(GEMINI_KEY, null).isNullOrBlank() ||
            secure.edit().putString(GEMINI_KEY, legacyKey).commit()
        // Retire unused OKX credentials and clear legacy storage only after Gemini migration succeeds.
        secure.edit().remove("okx_api_key").remove("okx_api_secret").remove("okx_api_passphrase").commit()
        if (migrated) legacy.edit().clear().commit()
    }
}
