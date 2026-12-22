package com.r5companion.data.telemetry.kamereon

import android.util.Log
import com.r5companion.data.telemetry.SecureTokenStore
import com.r5companion.data.telemetry.TelemetryProvider
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.HvacStatus
import com.r5companion.domain.model.RenaultCredentials
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.datetime.Clock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Flux Gigya -> JWT -> Kamereon. Toutes les propriétés restent nullables. */
@Singleton
class KamereonTelemetryProvider @Inject constructor(
    private val secureTokenStore: SecureTokenStore,
) : TelemetryProvider {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = HttpClient(Android)

    private var accountId: String? = null
    private var vin: String? = null

    override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
        while (true) {
            emit(currentTelemetry())
            delay(POLL_INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun currentTelemetry(): TelemetrySnapshot {
        val snapshot = TelemetrySnapshot(
            timestamp = Clock.System.now(),
            source = TelemetrySource.KAMEREON,
        )
        return try {
            val credentials = secureTokenStore.loadCredentials()
            val jwt = ensureJwt(credentials)
            val (account, vehicleVin) = ensureVehicleIds(jwt, credentials)
            val batteryBase = carAdapterUrl(credentials, account, vehicleVin, version = 2)
            val base = carAdapterUrl(credentials, account, vehicleVin)

            val battery = runCatching { getKamereon<BatteryStatusResponse>("$batteryBase/battery-status", jwt, credentials) }.getOrNull()
            val cockpit = runCatching { getKamereon<CockpitResponse>("$base/cockpit", jwt, credentials) }.getOrNull()
            val location = runCatching { getKamereon<LocationResponse>("$base/location", jwt, credentials) }.getOrNull()
            val hvac = runCatching { getKamereon<HvacResponse>("$base/hvac-status", jwt, credentials) }.getOrNull()

            snapshot.copy(
                batteryPct = battery?.batteryPct,
                rangeKm = battery?.rangeKm,
                chargingStatus = mapChargingStatus(battery?.chargingStatus),
                chargingPowerKw = battery?.chargingPowerKw,
                odometerKm = cockpit?.odometerKm,
                latitude = location?.latitude,
                longitude = location?.longitude,
                hvacStatus = mapHvacStatus(hvac?.statusCode),
            )
        } catch (exception: Exception) {
            Log.w(TAG, "Kamereon indisponible : ${exception.message}")
            snapshot
        }
    }

    fun resetSessionCache() {
        accountId = null
        vin = null
    }

    suspend fun verifyConnection(): String {
        val credentials = secureTokenStore.loadCredentials()
        val jwt = ensureJwt(credentials)
        val (account, vehicleVin) = ensureVehicleIds(jwt, credentials)
        val batteryBase = carAdapterUrl(credentials, account, vehicleVin, version = 2)
        val batteryPct = runCatching {
            getKamereon<BatteryStatusResponse>("$batteryBase/battery-status", jwt, credentials)
                .batteryPct
        }.getOrNull()
        val maskedVin = if (vehicleVin.length > 6) {
            "${vehicleVin.take(4)}…${vehicleVin.takeLast(4)}"
        } else {
            vehicleVin
        }
        val batteryInfo = batteryPct?.let { " · Batterie $it %" }.orEmpty()
        return "Connexion réussie · VIN $maskedVin$batteryInfo"
    }

    suspend fun fetchVehicleDetails(): VehicleDetailsDto? {
        val credentials = secureTokenStore.loadCredentials()
        val jwt = ensureJwt(credentials)
        val (account, vehicleVin) = ensureVehicleIds(jwt, credentials)
        return getKamereon<VehicleDetailsDto>(
            "${credentials.kamereonUrl}/commerce/v1/accounts/$account/vehicles/$vehicleVin/details",
            jwt,
            credentials,
        )
    }

    private suspend fun ensureJwt(credentials: RenaultCredentials): String {
        secureTokenStore.validJwt()?.let { return it }

        if (!credentials.isConfigured) {
            error("Identifiants Renault incomplets (à renseigner dans Réglages)")
        }

        val cooldownUntil = secureTokenStore.loginCooldownUntil()
        val now = System.currentTimeMillis()
        if (cooldownUntil > now) {
            val remainingMin = ((cooldownUntil - now) / 60_000L).coerceAtLeast(1)
            error("Compte Renault temporairement verrouillé. Nouvelle tentative dans $remainingMin min.")
        }

        var loginToken = secureTokenStore.loginToken()
        if (loginToken.isNullOrBlank()) {
            val login = client.submitForm(
                url = "${credentials.gigyaUrl}/accounts.login",
                formParameters = parameters {
                    append("ApiKey", credentials.gigyaApiKey)
                    append("loginID", credentials.email)
                    append("password", credentials.password)
                },
            ).decodeJson<GigyaLoginResponse>()
            val sessionToken = login.sessionInfo?.cookieValue
            if (sessionToken.isNullOrBlank()) {
                val rawMessage = login.errorMessage ?: "code ${login.errorCode}"
                val lockedOut = rawMessage.contains("locked", ignoreCase = true) ||
                    login.errorCode == GIGYA_LOCKED_OUT_CODE
                secureTokenStore.setLoginCooldown(
                    if (lockedOut) LOCKOUT_COOLDOWN_MS else GENERIC_FAILURE_COOLDOWN_MS,
                )
                error(
                    if (lockedOut) {
                        "Compte temporairement verrouillé par Renault après plusieurs tentatives. " +
                            "Réessaie dans 30 minutes."
                    } else {
                        "Connexion Gigya refusée : $rawMessage"
                    },
                )
            }
            secureTokenStore.clearLoginCooldown()
            loginToken = sessionToken
            secureTokenStore.saveLoginToken(sessionToken)
        }

        val jwt = client.submitForm(
            url = "${credentials.gigyaUrl}/accounts.getJWT",
            formParameters = parameters {
                append("ApiKey", credentials.gigyaApiKey)
                append("login_token", loginToken)
                append("fields", "data.personId,data.gigyaDataCenter")
                append("expiration", "900")
            },
        ).decodeJson<GigyaJwtResponse>().idToken ?: run {
            secureTokenStore.clearTokens()
            error("JWT Gigya absent (jeton expiré, réessayez)")
        }

        secureTokenStore.saveJwt(jwt, System.currentTimeMillis() + JWT_LIFETIME_MS)
        return jwt
    }

    private suspend fun ensureVehicleIds(
        jwt: String,
        credentials: RenaultCredentials,
    ): Pair<String, String> {
        accountId?.let { savedAccount ->
            vin?.let { savedVin -> return savedAccount to savedVin }
        }

        val loginToken = secureTokenStore.loginToken() ?: error("Login token Gigya absent")
        val accountInfo = client.submitForm(
            url = "${credentials.gigyaUrl}/accounts.getAccountInfo",
            formParameters = parameters {
                append("ApiKey", credentials.gigyaApiKey)
                append("login_token", loginToken)
            },
        ).decodeJson<GigyaAccountResponse>()
        val personId = accountInfo.data?.personId ?: error("personId Gigya absent")

        val person = getKamereon<PersonResponse>(
            "${credentials.kamereonUrl}/commerce/v1/persons/$personId",
            jwt,
            credentials,
        )
        val accounts = person.accounts.orEmpty()
            .filter { !it.accountId.isNullOrBlank() }
            .sortedBy { account ->
                val isMyRenault = account.accountType.equals("MYRENAULT", ignoreCase = true)
                val isActive = account.accountStatus.equals("ACTIVE", ignoreCase = true)
                if (isMyRenault && isActive) 0 else 1
            }
        if (accounts.isEmpty()) error("Compte Kamereon absent")

        val resolved = accounts.firstNotNullOfOrNull { account ->
            val currentAccount = account.accountId?.takeIf { it.isNotBlank() }
                ?: return@firstNotNullOfOrNull null
            val vehicles = runCatching {
                getKamereon<VehiclesResponse>(
                    "${credentials.kamereonUrl}/commerce/v1/accounts/$currentAccount/vehicles",
                    jwt,
                    credentials,
                )
            }.getOrNull()
            val currentVin = vehicles?.vehicleLinks
                ?.firstNotNullOfOrNull { link -> link.vin?.takeIf { it.isNotBlank() } }
            currentVin?.let { currentAccount to it }
        } ?: error("VIN Kamereon absent")

        accountId = resolved.first
        vin = resolved.second
        return resolved
    }

    private suspend inline fun <reified T> getKamereon(
        url: String,
        jwt: String,
        credentials: RenaultCredentials,
    ): T =
        client.get(url) {
            header("Content-type", "application/vnd.api+json")
            header("apikey", credentials.kamereonApiKey)
            header("x-gigya-id_token", jwt)
            parameter("country", credentials.country)
        }.decodeJson<T>()

    private suspend inline fun <reified T> io.ktor.client.statement.HttpResponse.decodeJson(): T =
        json.decodeFromString<T>(bodyAsText())

    private fun carAdapterUrl(
        credentials: RenaultCredentials,
        account: String,
        vehicleVin: String,
        version: Int = 1,
    ) = "${credentials.kamereonUrl}/commerce/v1/accounts/$account" +
        "/kamereon/kca/car-adapter/v$version/cars/$vehicleVin"

    private fun mapChargingStatus(code: Double?): ChargingStatus = when (code) {
        1.0 -> ChargingStatus.CHARGING
        0.2 -> ChargingStatus.COMPLETE
        0.0, 0.1, 0.3, 0.4 -> ChargingStatus.IDLE
        else -> ChargingStatus.UNKNOWN
    }

    private fun mapHvacStatus(code: String?): HvacStatus = when (code?.uppercase()) {
        "ON" -> HvacStatus.ON
        "OFF" -> HvacStatus.OFF
        else -> HvacStatus.UNKNOWN
    }

    private companion object {
        const val TAG = "KamereonTelemetry"
        const val POLL_INTERVAL_MS = 15 * 60_000L
        const val JWT_LIFETIME_MS = 14 * 60_000L
        const val GIGYA_LOCKED_OUT_CODE = 403042
        const val LOCKOUT_COOLDOWN_MS = 30 * 60_000L
        const val GENERIC_FAILURE_COOLDOWN_MS = 60_000L
    }
}
