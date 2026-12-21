package com.r5companion.data.telemetry.kamereon

import android.util.Log
import com.r5companion.BuildConfig
import com.r5companion.data.telemetry.SecureTokenStore
import com.r5companion.data.telemetry.TelemetryProvider
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.HvacStatus
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.parameters
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Flux Gigya -> JWT -> Kamereon. Toutes les propriétés restent nullables. */
@Singleton
class KamereonTelemetryProvider @Inject constructor(
    private val secureTokenStore: SecureTokenStore,
) : TelemetryProvider {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = HttpClient(Android) {
        install(ContentNegotiation) { json(this@KamereonTelemetryProvider.json) }
    }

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
            val jwt = ensureJwt()
            val (account, vehicleVin) = ensureVehicleIds(jwt)
            val base = carAdapterUrl(account, vehicleVin)

            val battery = runCatching { getKamereon<BatteryStatusResponse>("$base/battery-status", jwt) }.getOrNull()
            val cockpit = runCatching { getKamereon<CockpitResponse>("$base/cockpit", jwt) }.getOrNull()
            val location = runCatching { getKamereon<LocationResponse>("$base/location", jwt) }.getOrNull()
            val hvac = runCatching { getKamereon<HvacResponse>("$base/hvac-status", jwt) }.getOrNull()

            snapshot.copy(
                batteryPct = battery?.batteryStatus?.batteryLevel,
                rangeKm = battery?.batteryStatus?.remainingRange,
                chargingStatus = mapChargingStatus(battery?.batteryStatus?.chargingStatus?.code),
                chargingPowerKw = battery?.batteryStatus?.chargingPower,
                odometerKm = cockpit?.cockpit?.mileage,
                latitude = location?.location?.latitude,
                longitude = location?.location?.longitude,
                hvacStatus = mapHvacStatus(hvac?.hvacStatus?.code),
            )
        } catch (exception: Exception) {
            Log.w(TAG, "Kamereon indisponible : ${exception.message}")
            snapshot
        }
    }

    suspend fun fetchVehicleDetails(): VehicleDetailsDto? {
        val jwt = ensureJwt()
        val (account, vehicleVin) = ensureVehicleIds(jwt)
        val response = getKamereon<VehicleDetailsResponse>(
            "${BuildConfig.RENAULT_KAMEREON_URL}/commerce/v1/accounts/$account/vehicles/$vehicleVin/details",
            jwt,
        )
        return response.vehicleDetails
    }

    private suspend fun ensureJwt(): String {
        secureTokenStore.validJwt()?.let { return it }

        if (BuildConfig.RENAULT_GIGYA_API_KEY.isBlank() || BuildConfig.RENAULT_EMAIL.isBlank()) {
            error("Identifiants Renault non configurés (local.properties)")
        }

        var loginToken = secureTokenStore.loginToken()
        if (loginToken.isNullOrBlank()) {
            val login = client.submitForm(
                url = "${BuildConfig.RENAULT_GIGYA_URL}/accounts.login",
                formParameters = parameters {
                    append("ApiKey", BuildConfig.RENAULT_GIGYA_API_KEY)
                    append("loginID", BuildConfig.RENAULT_EMAIL)
                    append("password", BuildConfig.RENAULT_PASSWORD)
                },
            ).body<GigyaLoginResponse>()
            loginToken = login.sessionInfo?.cookieValue
                ?: error("Connexion Gigya refusée : ${login.errorMessage}")
            secureTokenStore.saveLoginToken(loginToken)
        }

        val jwt = client.submitForm(
            url = "${BuildConfig.RENAULT_GIGYA_URL}/accounts.getJWT",
            formParameters = parameters {
                append("ApiKey", BuildConfig.RENAULT_GIGYA_API_KEY)
                append("login_token", loginToken)
                append("fields", "data.personId,data.gigyaDataCenter")
                append("expiration", "900")
            },
        ).body<GigyaJwtResponse>().idToken ?: error("JWT Gigya absent")

        secureTokenStore.saveJwt(jwt, System.currentTimeMillis() + JWT_LIFETIME_MS)
        return jwt
    }

    private suspend fun ensureVehicleIds(jwt: String): Pair<String, String> {
        accountId?.let { savedAccount ->
            vin?.let { savedVin -> return savedAccount to savedVin }
        }

        val loginToken = secureTokenStore.loginToken() ?: error("Login token Gigya absent")
        val accountInfo = client.submitForm(
            url = "${BuildConfig.RENAULT_GIGYA_URL}/accounts.getAccountInfo",
            formParameters = parameters {
                append("ApiKey", BuildConfig.RENAULT_GIGYA_API_KEY)
                append("login_token", loginToken)
            },
        ).body<GigyaAccountResponse>()
        val personId = accountInfo.data?.personId ?: error("personId Gigya absent")

        val person = getKamereon<PersonResponse>(
            "${BuildConfig.RENAULT_KAMEREON_URL}/commerce/v1/persons/$personId",
            jwt,
        )
        val resolvedAccount = person.accounts?.firstOrNull()?.accountId
            ?: error("Compte Kamereon absent")
        val vehicles = getKamereon<VehiclesResponse>(
            "${BuildConfig.RENAULT_KAMEREON_URL}/commerce/v1/accounts/$resolvedAccount/vehicles",
            jwt,
        )
        val resolvedVin = vehicles.accounts?.firstOrNull()?.vehicles?.firstOrNull()?.vin
            ?: error("VIN Kamereon absent")

        accountId = resolvedAccount
        vin = resolvedVin
        return resolvedAccount to resolvedVin
    }

    private suspend inline fun <reified T> getKamereon(url: String, jwt: String): T =
        client.get(url) {
            header("Content-type", "application/vnd.api+json")
            header("apikey", BuildConfig.RENAULT_KAMEREON_API_KEY)
            header("x-gigya-id_token", jwt)
            parameter("country", BuildConfig.RENAULT_COUNTRY)
        }.body<T>()

    private fun carAdapterUrl(account: String, vehicleVin: String) =
        "${BuildConfig.RENAULT_KAMEREON_URL}/commerce/v1/accounts/$account" +
            "/kamereon/kca/car-adapter/v1/cars/$vehicleVin"

    private fun mapChargingStatus(code: String?) = when (code?.uppercase()) {
        "CHARGING" -> ChargingStatus.CHARGING
        "CHARGE_COMPLETE", "COMPLETE" -> ChargingStatus.COMPLETE
        "NOT_CHARGING" -> ChargingStatus.IDLE
        else -> ChargingStatus.UNKNOWN
    }

    private fun mapHvacStatus(code: String?) = when (code?.uppercase()) {
        "ON" -> HvacStatus.ON
        "OFF" -> HvacStatus.OFF
        else -> HvacStatus.UNKNOWN
    }

    private companion object {
        const val TAG = "KamereonTelemetry"
        const val POLL_INTERVAL_MS = 15 * 60_000L
        const val JWT_LIFETIME_MS = 14 * 60_000L
    }
}
