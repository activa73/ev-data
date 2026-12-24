package com.activa73.evdata.domain.model

data class RenaultCredentials(
    val email: String = "",
    val password: String = "",
    val gigyaApiKey: String = DEFAULT_GIGYA_API_KEY,
    val kamereonApiKey: String = DEFAULT_KAMEREON_API_KEY,
    val country: String = DEFAULT_COUNTRY,
    val gigyaUrl: String = DEFAULT_GIGYA_URL,
    val kamereonUrl: String = DEFAULT_KAMEREON_URL,
) {
    val isConfigured: Boolean
        get() = email.isNotBlank() &&
            password.isNotBlank() &&
            gigyaApiKey.isNotBlank() &&
            kamereonApiKey.isNotBlank()

    fun normalized(): RenaultCredentials = copy(
        email = email.trim(),
        gigyaApiKey = gigyaApiKey.trim(),
        kamereonApiKey = kamereonApiKey.trim(),
        country = country.trim().uppercase().ifBlank { DEFAULT_COUNTRY },
        gigyaUrl = gigyaUrl.trim().trimEnd('/').ifBlank { DEFAULT_GIGYA_URL },
        kamereonUrl = kamereonUrl.trim().trimEnd('/').ifBlank { DEFAULT_KAMEREON_URL },
    )

    companion object {
        const val DEFAULT_COUNTRY = "FR"
        const val DEFAULT_GIGYA_URL = "https://accounts.eu1.gigya.com"
        const val DEFAULT_KAMEREON_URL = "https://api-wired-prod-1-euw1.wrd-aws.com"

        /** Clés publiques client (Europe) utilisées par l'app My Renault. */
        const val DEFAULT_GIGYA_API_KEY =
            "3_VgdkgtIRH3AdHvJm-cjV2ug2EFE0lxt0IJzMC4MFqZjFpn_GYFXVdNZ19L7wZX0N"
        const val DEFAULT_KAMEREON_API_KEY = "YjkKtHmGfaceeuExUDKGxrLZGGvtVS0J"
    }
}
