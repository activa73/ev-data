package com.r5companion.data.telemetry

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Tokens Renault stockés dans EncryptedSharedPreferences (clé maître dans le Keystore). */
@Singleton
class SecureTokenStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val preferences = EncryptedSharedPreferences.create(
        context,
        "r5_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun saveJwt(token: String, expiresAtMs: Long) {
        preferences.edit()
            .putString(KEY_JWT, token)
            .putLong(KEY_EXPIRY, expiresAtMs)
            .apply()
    }

    fun validJwt(): String? {
        val token = preferences.getString(KEY_JWT, null) ?: return null
        val expiry = preferences.getLong(KEY_EXPIRY, 0L)
        return if (expiry > System.currentTimeMillis() + CLOCK_SKEW_MS) token else null
    }

    fun saveLoginToken(token: String) {
        preferences.edit().putString(KEY_LOGIN_TOKEN, token).apply()
    }

    fun loginToken(): String? = preferences.getString(KEY_LOGIN_TOKEN, null)

    fun clear() {
        preferences.edit().clear().apply()
    }

    private companion object {
        const val KEY_JWT = "gigya_jwt"
        const val KEY_EXPIRY = "gigya_jwt_expiry"
        const val KEY_LOGIN_TOKEN = "gigya_login_token"
        const val CLOCK_SKEW_MS = 60_000L
    }
}
