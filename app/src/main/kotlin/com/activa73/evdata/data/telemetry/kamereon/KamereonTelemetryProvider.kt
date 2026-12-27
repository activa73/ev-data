package com.activa73.evdata.data.telemetry.kamereon

import android.content.Context
import android.util.Log
import com.activa73.evdata.data.telemetry.SecureTokenStore
import com.activa73.evdata.data.telemetry.TelemetryProvider
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.EvSettingsTelemetry
import com.activa73.evdata.domain.model.HvacStatus
import com.activa73.evdata.domain.model.RenaultCredentials
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.VehicleTelemetryDetails
import com.activa73.evdata.domain.repository.TripRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Flux Gigya -> JWT -> Kamereon. Toutes les propriétés restent nullables. */
@Singleton
class KamereonTelemetryProvider @Inject constructor(
    private val secureTokenStore: SecureTokenStore,
    private val tripRepository: TripRepository,
    @ApplicationContext private val appContext: Context,
) : TelemetryProvider {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val client = HttpClient(Android)
    private val pollingPolicy = KamereonPollingPolicy()
    private val fetchMutex = Mutex()

    private var accountId: String? = null
    private var vin: String? = null

    @Volatile
    private var pendingRateLimited = false

    @Volatile
    private var pendingRetryAfterMs: Long? = null

    @Volatile
    private var cachedDetails: VehicleTelemetryDetails? = null

    @Volatile
    private var cachedVehicleSummary: VehicleDetailsDto? = null

    @Volatile
    private var lastSnapshot: TelemetrySnapshot? = null

    @Volatile
    private var lastSocLevelsFetchAttemptMs: Long = 0L

    private fun cachePrefs() = appContext.getSharedPreferences("kamereon_cache", Context.MODE_PRIVATE)

    private fun persistedSocTargetPct(): Int? =
        cachePrefs().getInt(KEY_SOC_TARGET_PCT, -1).takeIf { it in 0..100 }

    private fun persistSocTargetPct(value: Int?) {
        if (value != null && value in 0..100) {
            cachePrefs().edit().putInt(KEY_SOC_TARGET_PCT, value).apply()
        }
    }

    private fun persistedDetails(): VehicleTelemetryDetails? =
        persistedSocTargetPct()?.let { target ->
            VehicleTelemetryDetails(evSettings = EvSettingsTelemetry(socTargetPct = target))
        }

    private fun detailsWithTargetFallback(details: VehicleTelemetryDetails?): VehicleTelemetryDetails? {
        val target = persistedSocTargetPct() ?: return details
        if (details == null) {
            return VehicleTelemetryDetails(evSettings = EvSettingsTelemetry(socTargetPct = target))
        }
        if (details.evSettings?.socTargetPct != null) return details
        return details.copy(
            evSettings = (details.evSettings ?: EvSettingsTelemetry()).copy(socTargetPct = target),
        )
    }

    override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
        var previousSnapshot: TelemetrySnapshot? = null
        while (true) {
            val activeTripBeforeFetch = runCatching { tripRepository.findActiveTrip() != null }
                .getOrDefault(false)
            val mode = selectTelemetryFetchMode(
                activeTrip = activeTripBeforeFetch,
                charging = previousSnapshot?.let { isVehicleCharging(it) } ?: false,
            )
            val snapshot = fetchMutex.withLock {
                pendingRateLimited = false
                pendingRetryAfterMs = null
                val fetched = fetchTelemetry(mode)
                applyRateLimitOutcome(Clock.System.now().toEpochMilliseconds())
                fetched
            }
            emit(snapshot)
            val activeTrip = runCatching { tripRepository.findActiveTrip() != null }
                .getOrDefault(false)
            val charging = isVehicleCharging(snapshot)
            val active = isVehicleActive(snapshot, previousSnapshot, activeTrip)
            previousSnapshot = snapshot
            val delayMs = pollingPolicy.nextDelayMs(
                nowMs = Clock.System.now().toEpochMilliseconds(),
                charging = charging,
                active = active,
            )
            if (active || delayMs <= ACTIVE_POLL_INTERVAL_MS) {
                delay(delayMs)
            } else {
                // Permet de basculer rapidement en polling actif dès qu'un trajet démarre.
                var remainingMs = delayMs
                while (remainingMs > 0L) {
                    val chunk = remainingMs.coerceAtMost(TRIP_WAKE_CHECK_INTERVAL_MS)
                    delay(chunk)
                    remainingMs -= chunk
                    val activeNow = runCatching { tripRepository.findActiveTrip() != null }
                        .getOrDefault(false)
                    if (activeNow) break
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot {
        val activeTrip = runCatching { tripRepository.findActiveTrip() != null }
            .getOrDefault(false)
        val effectiveMode = if (mode == TelemetryFetchMode.FULL && activeTrip) {
            TelemetryFetchMode.LIGHTWEIGHT
        } else {
            mode
        }
        return fetchMutex.withLock {
            val nowMs = Clock.System.now().toEpochMilliseconds()
            if (pollingPolicy.rateLimitRemainingMs(nowMs) > 0L) {
                return@withLock rateLimitedSnapshot()
            }
            pendingRateLimited = false
            pendingRetryAfterMs = null
            val snapshot = fetchTelemetry(effectiveMode)
            applyRateLimitOutcome(Clock.System.now().toEpochMilliseconds())
            snapshot
        }
    }

    private fun applyRateLimitOutcome(nowMs: Long) {
        if (pendingRateLimited) {
            pollingPolicy.onRateLimited(nowMs, pendingRetryAfterMs)
            Log.w(TAG, "HTTP 429 Kamereon : backoff appliqué")
        } else {
            pollingPolicy.onSuccess()
        }
    }

    private fun rateLimitedSnapshot(): TelemetrySnapshot {
        val now = Clock.System.now()
        val base = lastSnapshot ?: TelemetrySnapshot(
            timestamp = now,
            source = TelemetrySource.KAMEREON,
            details = detailsWithTargetFallback(cachedDetails ?: persistedDetails()),
        )
        return base.copy(
            timestamp = now,
            chargingStatus = ChargingStatus.UNKNOWN,
            source = TelemetrySource.KAMEREON,
            details = detailsWithTargetFallback(base.details),
        )
    }

    private suspend fun fetchTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot {
        val lightweight = mode != TelemetryFetchMode.FULL
        val batteryOnly = mode == TelemetryFetchMode.BATTERY_ONLY
        val startedAtNs = System.nanoTime()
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
            val commerce = "${credentials.kamereonUrl}/commerce/v1/accounts/$account"
            val kcm = "$commerce/kamereon/kcm"
            val cached = cachedDetails

            val battery = runCatching { getKamereon<BatteryStatusResponse>("$batteryBase/battery-status", jwt, credentials) }.getOrNull()
            val cockpit = if (batteryOnly) {
                null
            } else {
                runCatching { getKamereon<CockpitResponse>("$base/cockpit", jwt, credentials) }.getOrNull()
            }
            val location = if (batteryOnly) {
                null
            } else {
                runCatching { getKamereon<LocationResponse>("$base/location", jwt, credentials) }.getOrNull()
            }
            val hvac = if (lightweight) {
                null
            } else {
                runCatching { getKamereon<HvacResponse>("$base/hvac-status", jwt, credentials) }.getOrNull()
            }
            val vehicleDetails = if (lightweight) {
                null
            } else {
                runCatching {
                    getKamereon<VehicleDetailsDto>("$commerce/vehicles/$vehicleVin/details", jwt, credentials)
                }.getOrNull()?.withVehicleSummaryFallback(cachedVehicleSummary)
            }
            val contracts = if (lightweight) {
                null
            } else {
                runCatching {
                    getKamereon<List<VehicleContractDto>>(
                        "$commerce/vehicles/$vehicleVin/contracts",
                        jwt,
                        credentials,
                        extraParams = mapOf(
                            "locale" to "fr_FR",
                            "brand" to "RENAULT",
                            "connectedServicesContracts" to "true",
                            "warranty" to "true",
                            "warrantyMaintenanceContracts" to "true",
                        ),
                    )
                }.getOrNull()
            }
            val evSettings = if (lightweight) {
                null
            } else {
                runCatching {
                    getKamereon<EvSettingsResponse>("$kcm/v1/vehicles/$vehicleVin/ev/settings", jwt, credentials)
                }.getOrNull()
            }
            // En charge, la cible SOC est utile à l'UI : on la rafraîchit en mode batterie seule,
            // mais de façon espacée pour ne pas déclencher le rate limit Kamereon.
            val nowMs = Clock.System.now().toEpochMilliseconds()
            val knownSocTarget = cached?.evSettings?.socTargetPct ?: persistedSocTargetPct()
            val shouldFetchSocLevels = !lightweight || (
                batteryOnly && (
                    knownSocTarget == null ||
                        nowMs - lastSocLevelsFetchAttemptMs >= SOC_LEVELS_REFRESH_INTERVAL_MS
                    )
                )
            val socLevels = if (!shouldFetchSocLevels) {
                null
            } else {
                if (batteryOnly) lastSocLevelsFetchAttemptMs = nowMs
                runCatching {
                    getKamereon<EvSocLevelsResponse>("$kcm/v1/vehicles/$vehicleVin/ev/soc-levels", jwt, credentials)
                }.getOrNull()
            }

            val batteryTelemetry = battery?.toBatteryTelemetry()
            val freshEvTelemetry = mapEvSettingsTelemetry(evSettings, socLevels)
            val persistedTarget = freshEvTelemetry?.socTargetPct?.also { persistSocTargetPct(it) }
                ?: persistedSocTargetPct()
            val cachedEvTelemetry = cached?.evSettings
            val evTelemetry = when {
                freshEvTelemetry == null -> {
                    val fallback = cachedEvTelemetry?.let { cachedEv ->
                        if (cachedEv.socTargetPct != null) {
                            cachedEv
                        } else {
                            cachedEv.copy(socTargetPct = persistedTarget)
                        }
                    }
                    fallback ?: persistedTarget?.let { EvSettingsTelemetry(socTargetPct = it) }
                }
                lightweight && cachedEvTelemetry != null -> cachedEvTelemetry.copy(
                    socMinPct = freshEvTelemetry.socMinPct ?: cachedEvTelemetry.socMinPct,
                    socTargetPct = freshEvTelemetry.socTargetPct
                        ?: cachedEvTelemetry.socTargetPct
                        ?: persistedTarget,
                    socLevelsUpdatedAt = freshEvTelemetry.socLevelsUpdatedAt
                        ?: cachedEvTelemetry.socLevelsUpdatedAt,
                )
                else -> freshEvTelemetry.copy(
                    socTargetPct = freshEvTelemetry.socTargetPct ?: persistedTarget,
                )
            }
            val climateTelemetry = hvac?.toClimateTelemetry()
            val locationTelemetry = location?.toLocationTelemetry()
            val identityTelemetry = vehicleDetails?.toIdentityTelemetry()
            val contractsTelemetry = contracts.orEmpty().toContractsTelemetry()

            val mergedDetails = VehicleTelemetryDetails(
                battery = batteryTelemetry ?: if (lightweight) cached?.battery else null,
                evSettings = evTelemetry ?: if (lightweight) cached?.evSettings else null,
                climate = climateTelemetry ?: if (lightweight) cached?.climate else null,
                location = locationTelemetry ?: if (lightweight) cached?.location else null,
                identity = identityTelemetry ?: if (lightweight) cached?.identity else null,
                contracts = if (lightweight) cached?.contracts.orEmpty() else contractsTelemetry,
                cockpitUpdatedAt = parseKamereonInstant(cockpit?.updatedAtRaw)
                    ?: if (lightweight) cached?.cockpitUpdatedAt else null,
                fuelQuantity = cockpit?.fuelQuantity
                    ?: if (lightweight) cached?.fuelQuantity else null,
                syncedAt = Clock.System.now(),
            )
            cachedDetails = mergedDetails
            val hvacStatus = if (lightweight) {
                cached?.climate?.status ?: HvacStatus.UNKNOWN
            } else {
                mapHvacStatus(hvac?.statusCode)
            }
            val fallback = if (batteryOnly) lastSnapshot else null
            val result = snapshot.copy(
                batteryPct = battery?.batteryPct ?: fallback?.batteryPct,
                rangeKm = battery?.rangeKm ?: fallback?.rangeKm,
                chargingStatus = mapChargingStatus(battery?.chargingStatus),
                chargingPowerKw = battery?.chargingPowerKw,
                odometerKm = cockpit?.odometerKm ?: fallback?.odometerKm,
                latitude = location?.latitude ?: fallback?.latitude,
                longitude = location?.longitude ?: fallback?.longitude,
                hvacStatus = hvacStatus,
                details = mergedDetails,
            )
            if (result.batteryPct != null) lastSnapshot = result
            logKamereonCadence(
                appContext = appContext,
                mode = mode,
                batteryTelemetry = batteryTelemetry,
                locationTelemetry = locationTelemetry,
                cockpitUpdatedAt = mergedDetails.cockpitUpdatedAt,
                durationMs = (System.nanoTime() - startedAtNs) / 1_000_000L,
            )
            result
        } catch (exception: Exception) {
            Log.w(TAG, "Kamereon indisponible : ${exception.message}")
            snapshot.copy(details = detailsWithTargetFallback(cachedDetails ?: persistedDetails()))
        }
    }

    fun resetSessionCache() {
        accountId = null
        vin = null
        cachedDetails = null
        cachedVehicleSummary = null
        lastSnapshot = null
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
        val maskedVin = maskVehicleVin(vehicleVin)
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

    suspend fun runDiagnostic(): List<KamereonEndpointDiagnostic> {
        val credentials = secureTokenStore.loadCredentials()
        if (!credentials.isConfigured) {
            error("Identifiants Renault incomplets (à renseigner dans Réglages)")
        }
        val jwt = ensureJwt(credentials)
        val (account, vehicleVin) = ensureVehicleIds(jwt, credentials)

        val endpoints = buildKamereonDiagnosticEndpoints(credentials, account, vehicleVin)

        return endpoints.map { endpoint ->
            try {
                val response = client.get(endpoint.url) {
                    header("Content-type", "application/vnd.api+json")
                    header("apikey", credentials.kamereonApiKey)
                    header("x-gigya-id_token", jwt)
                    parameter("country", credentials.country)
                    endpoint.params.forEach { (key, value) -> parameter(key, value) }
                }
                KamereonEndpointDiagnostic(
                    name = endpoint.name,
                    url = endpoint.url,
                    status = response.status.value,
                    body = response.bodyAsText(),
                    error = null,
                )
            } catch (exception: Exception) {
                KamereonEndpointDiagnostic(
                    name = endpoint.name,
                    url = endpoint.url,
                    status = null,
                    body = null,
                    error = "${exception::class.simpleName}: ${exception.message}",
                )
            }
        }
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
            vehicles?.vehicleLinks?.firstNotNullOfOrNull { link ->
                link.vin?.takeIf { it.isNotBlank() }?.let { currentVin ->
                    Triple(currentAccount, currentVin, link.vehicleDetails)
                }
            }
        } ?: error("VIN Kamereon absent")

        val resolvedAccountId = resolved.first
        val resolvedVin = resolved.second
        accountId = resolvedAccountId
        vin = resolvedVin
        cachedVehicleSummary = resolved.third
        return resolvedAccountId to resolvedVin
    }

    private suspend inline fun <reified T> getKamereon(
        url: String,
        jwt: String,
        credentials: RenaultCredentials,
        extraParams: Map<String, String> = emptyMap(),
    ): T =
        client.get(url) {
            header("Content-type", "application/vnd.api+json")
            header("apikey", credentials.kamereonApiKey)
            header("x-gigya-id_token", jwt)
            parameter("country", credentials.country)
            extraParams.forEach { (key, value) -> parameter(key, value) }
        }.decodeJson<T>()

    private suspend inline fun <reified T> HttpResponse.decodeJson(): T {
        if (status == HttpStatusCode.TooManyRequests) {
            val retryAfterMs = parseRetryAfterMs(headers[HttpHeaders.RetryAfter])
            pendingRateLimited = true
            pendingRetryAfterMs = retryAfterMs
            throw KamereonRateLimitException(retryAfterMs)
        }
        return json.decodeFromString<T>(bodyAsText())
    }

    private class KamereonRateLimitException(retryAfterMs: Long?) :
        IllegalStateException("HTTP 429 Kamereon (Retry-After=${retryAfterMs ?: "absent"})")

    private fun carAdapterUrl(
        credentials: RenaultCredentials,
        account: String,
        vehicleVin: String,
        version: Int = 1,
    ) = "${credentials.kamereonUrl}/commerce/v1/accounts/$account" +
        "/kamereon/kca/car-adapter/v$version/cars/$vehicleVin"

    private companion object {
        const val TAG = "KamereonTelemetry"
        const val KEY_SOC_TARGET_PCT = "soc_target_pct"
        const val SOC_LEVELS_REFRESH_INTERVAL_MS = 15 * 60_000L
        const val ACTIVE_POLL_INTERVAL_MS = 30_000L
        const val TRIP_WAKE_CHECK_INTERVAL_MS = 15_000L
        const val MAX_CADENCE_LOG_BYTES = 100_000L
        const val JWT_LIFETIME_MS = 14 * 60_000L
        const val GIGYA_LOCKED_OUT_CODE = 403042
        const val LOCKOUT_COOLDOWN_MS = 30 * 60_000L
        const val GENERIC_FAILURE_COOLDOWN_MS = 60_000L
    }
}
