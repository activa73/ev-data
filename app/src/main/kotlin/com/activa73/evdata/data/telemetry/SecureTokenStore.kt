package com.activa73.evdata.data.telemetry

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.activa73.evdata.BuildConfig
import com.activa73.evdata.domain.model.RenaultCredentials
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

    fun loginCooldownUntil(): Long = preferences.getLong(KEY_LOGIN_COOLDOWN_UNTIL, 0L)

    fun setLoginCooldown(durationMs: Long) {
        preferences.edit()
            .putLong(KEY_LOGIN_COOLDOWN_UNTIL, System.currentTimeMillis() + durationMs)
            .apply()
    }

    fun clearLoginCooldown() {
        preferences.edit().remove(KEY_LOGIN_COOLDOWN_UNTIL).apply()
    }

    fun saveCredentials(credentials: RenaultCredentials) {
        val clean = credentials.normalized()
        preferences.edit()
            .putString(KEY_EMAIL, clean.email)
            .putString(KEY_PASSWORD, clean.password)
            .putString(KEY_GIGYA_API_KEY, clean.gigyaApiKey)
            .putString(KEY_KAMEREON_API_KEY, clean.kamereonApiKey)
            .putString(KEY_COUNTRY, clean.country)
            .putString(KEY_GIGYA_URL, clean.gigyaUrl)
            .putString(KEY_KAMEREON_URL, clean.kamereonUrl)
            .remove(KEY_JWT)
            .remove(KEY_EXPIRY)
            .remove(KEY_LOGIN_TOKEN)
            .remove(KEY_LOGIN_COOLDOWN_UNTIL)
            .apply()
    }

    fun loadCredentials(): RenaultCredentials = RenaultCredentials(
        email = preferences.getString(KEY_EMAIL, null)
            ?: BuildConfig.RENAULT_EMAIL,
        password = preferences.getString(KEY_PASSWORD, null)
            ?: BuildConfig.RENAULT_PASSWORD,
        gigyaApiKey = (preferences.getString(KEY_GIGYA_API_KEY, null)
            ?: BuildConfig.RENAULT_GIGYA_API_KEY).ifBlank { RenaultCredentials.DEFAULT_GIGYA_API_KEY },
        kamereonApiKey = (preferences.getString(KEY_KAMEREON_API_KEY, null)
            ?: BuildConfig.RENAULT_KAMEREON_API_KEY).ifBlank { RenaultCredentials.DEFAULT_KAMEREON_API_KEY },
        country = (preferences.getString(KEY_COUNTRY, null)
            ?: BuildConfig.RENAULT_COUNTRY).ifBlank { RenaultCredentials.DEFAULT_COUNTRY },
        gigyaUrl = (preferences.getString(KEY_GIGYA_URL, null)
            ?: BuildConfig.RENAULT_GIGYA_URL).ifBlank { RenaultCredentials.DEFAULT_GIGYA_URL },
        kamereonUrl = (preferences.getString(KEY_KAMEREON_URL, null)
            ?: BuildConfig.RENAULT_KAMEREON_URL).ifBlank { RenaultCredentials.DEFAULT_KAMEREON_URL },
    ).normalized()

    fun clearTokens() {
        preferences.edit()
            .remove(KEY_JWT)
            .remove(KEY_EXPIRY)
            .remove(KEY_LOGIN_TOKEN)
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    private companion object {
        const val KEY_JWT = "gigya_jwt"
        const val KEY_EXPIRY = "gigya_jwt_expiry"
        const val KEY_LOGIN_TOKEN = "gigya_login_token"
        const val KEY_LOGIN_COOLDOWN_UNTIL = "gigya_login_cooldown_until"
        const val KEY_EMAIL = "renault_email"
        const val KEY_PASSWORD = "renault_password"
        const val KEY_GIGYA_API_KEY = "renault_gigya_api_key"
        const val KEY_KAMEREON_API_KEY = "renault_kamereon_api_key"
        const val KEY_COUNTRY = "renault_country"
        const val KEY_GIGYA_URL = "renault_gigya_url"
        const val KEY_KAMEREON_URL = "renault_kamereon_url"
        const val CLOCK_SKEW_MS = 60_000L
    }
}
