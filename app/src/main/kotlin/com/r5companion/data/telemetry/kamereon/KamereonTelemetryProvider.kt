package com.r5companion.data.telemetry.kamereon

import android.content.Context
import android.util.Log
import com.r5companion.data.telemetry.SecureTokenStore
import com.r5companion.data.telemetry.TelemetryProvider
import com.r5companion.domain.model.BatteryTelemetry
import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.ClimateTelemetry
import com.r5companion.domain.model.EvProgramTelemetry
import com.r5companion.domain.model.EvSettingsTelemetry
import com.r5companion.domain.model.HvacStatus
import com.r5companion.domain.model.LocationTelemetry
import com.r5companion.domain.model.RenaultCredentials
import com.r5companion.domain.model.TelemetryFetchMode
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.model.VehicleContractTelemetry
import com.r5companion.domain.model.VehicleIdentityTelemetry
import com.r5companion.domain.model.VehicleTelemetryDetails
import com.r5companion.domain.repository.TripRepository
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
import java.io.File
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
    private var lastSnapshot: TelemetrySnapshot? = null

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
        return (lastSnapshot ?: TelemetrySnapshot(
            timestamp = now,
            source = TelemetrySource.KAMEREON,
            details = cachedDetails,
        )).copy(
            timestamp = now,
            chargingStatus = ChargingStatus.UNKNOWN,
            source = TelemetrySource.KAMEREON,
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
                }.getOrNull()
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
            val socLevels = if (lightweight) {
                null
            } else {
                runCatching {
                    getKamereon<EvSocLevelsResponse>("$kcm/v1/vehicles/$vehicleVin/ev/soc-levels", jwt, credentials)
                }.getOrNull()
            }

            val batteryTelemetry = battery?.attributes?.let { attrs ->
                BatteryTelemetry(
                    levelPct = attrs.batteryLevel,
                    autonomyKm = attrs.batteryAutonomy,
                    temperatureC = attrs.batteryTemperature,
                    capacityKwh = attrs.batteryCapacity,
                    availableEnergyKwh = attrs.batteryAvailableEnergy,
                    plugStatus = attrs.plugStatus,
                    chargingStatusRaw = attrs.chargingStatus,
                    chargingPowerKw = attrs.chargingInstantaneousPower,
                    chargingRemainingTimeMin = attrs.chargingRemainingTime,
                    v2lStatusDisplay = attrs.v2lStatusDisplay,
                    updatedAt = parseInstant(attrs.timestamp),
                    chargingStatusUpdatedAt = parseInstant(attrs.chargingStatusLastUpdate),
                    chargingRemainingUpdatedAt = parseInstant(attrs.chargingRemainingLastUpdate),
                )
            }
            val evTelemetry = if (evSettings != null || socLevels != null) {
                EvSettingsTelemetry(
                    delegatedActivated = evSettings?.delegatedActivated,
                    chargeMode = evSettings?.chargeModeRq,
                    chargeTimeStart = evSettings?.chargeTimeStart,
                    chargeDurationMin = evSettings?.chargeDuration,
                    preconditioningTemperatureC = evSettings?.preconditioningTemperature,
                    preconditioningHeatedSteeringWheel = evSettings?.preconditioningHeatedStrgWheel,
                    preconditioningHeatedLeftSeat = evSettings?.preconditioningHeatedLeftSeat,
                    preconditioningHeatedRightSeat = evSettings?.preconditioningHeatedRightSeat,
                    programs = evSettings?.programs.orEmpty().map { program ->
                        EvProgramTelemetry(
                            activationStatus = program.programActivationStatus,
                            type = program.programType,
                            departureTime = program.programDepartureTime,
                            monday = program.monday,
                            tuesday = program.tuesday,
                            wednesday = program.wednesday,
                            thursday = program.thursday,
                            friday = program.friday,
                            saturday = program.saturday,
                            sunday = program.sunday,
                        )
                    },
                    settingsUpdatedAt = parseInstant(evSettings?.lastSettingsUpdateTimestamp),
                    socMinPct = socLevels?.socMin,
                    socTargetPct = socLevels?.socTarget,
                    socLevelsUpdatedAt = parseInstant(socLevels?.lastEnergyUpdateTimestamp),
                )
            } else {
                null
            }
            val climateTelemetry = hvac?.let { response ->
                ClimateTelemetry(
                    status = mapHvacStatus(response.statusCode),
                    internalTemperatureC = response.internalTemperatureC,
                    socThresholdPct = response.socThresholdPct,
                    updatedAt = parseInstant(response.updatedAtRaw),
                )
            }
            val locationTelemetry = location?.let { response ->
                LocationTelemetry(
                    latitude = response.latitude,
                    longitude = response.longitude,
                    updatedAt = parseInstant(response.updatedAtRaw),
                )
            }
            val identityTelemetry = vehicleDetails?.let { details ->
                VehicleIdentityTelemetry(
                    vin = details.vin,
                    registrationNumber = details.registrationNumber,
                    registrationDate = details.registrationDate,
                    firstRegistrationDate = details.firstRegistrationDate,
                    manufacturingDate = details.manufacturingDate,
                    deliveryDate = details.deliveryDate,
                    passToSalesDate = details.passToSalesDate,
                    brand = details.brand?.label,
                    model = details.model?.label,
                    modelCode = details.model?.code,
                    version = details.version?.code,
                    energy = details.energy?.label,
                    energyCode = details.energy?.code,
                    engineEnergyType = details.engineEnergyType,
                    batteryType = details.batteryType,
                    battery = details.battery?.label ?: details.battery?.code,
                    engineType = details.engineType,
                    engineRatio = details.engineRatio,
                    gearbox = details.gearbox?.label ?: details.gearbox?.code,
                    bodyType = details.bodyType?.label ?: details.bodyType?.code,
                    steeringSide = details.steeringSide?.label ?: details.steeringSide?.code,
                    radioType = details.radioType?.label ?: details.radioType?.code,
                    tcu = details.tcu?.label ?: details.tcu?.code,
                    family = details.family?.label ?: details.family?.code,
                    deliveryCountry = details.deliveryCountry?.label ?: details.deliveryCountry?.code,
                    registrationCountry = details.registrationCountry?.label
                        ?: details.registrationCountry?.code,
                    geographicalDeliveryArea = details.geographicalDeliveryArea?.label
                        ?: details.geographicalDeliveryArea?.code,
                    yearsOfMaintenance = details.yearsOfMaintenance,
                    connectivityTechnology = details.connectivityTechnology,
                    easyConnectStore = details.easyConnectStore,
                    electrical = details.electrical,
                    premiumSubscribed = details.premiumSubscribed,
                    radioCode = details.radioCode,
                    vcd = details.vcd,
                )
            }
            val contractsTelemetry = contracts.orEmpty().map { contract ->
                VehicleContractTelemetry(
                    code = contract.code,
                    type = contract.type,
                    description = contract.description,
                    status = contract.status,
                    statusLabel = contract.statusLabel,
                    startDate = contract.startDate,
                    endDate = contract.endDate,
                    durationMonths = contract.durationMonths,
                    connectivityType = contract.connectivityType,
                    manager = contract.manager,
                    salesOption = contract.salesOption,
                    price = contract.price,
                    currency = contract.currency,
                )
            }

            val mergedDetails = VehicleTelemetryDetails(
                battery = batteryTelemetry ?: if (lightweight) cached?.battery else null,
                evSettings = evTelemetry ?: if (lightweight) cached?.evSettings else null,
                climate = climateTelemetry ?: if (lightweight) cached?.climate else null,
                location = locationTelemetry ?: if (lightweight) cached?.location else null,
                identity = identityTelemetry ?: if (lightweight) cached?.identity else null,
                contracts = if (lightweight) cached?.contracts.orEmpty() else contractsTelemetry,
                cockpitUpdatedAt = parseInstant(cockpit?.updatedAtRaw)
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
            logCadence(
                mode = mode,
                batteryTelemetry = batteryTelemetry,
                locationTelemetry = locationTelemetry,
                cockpitUpdatedAt = mergedDetails.cockpitUpdatedAt,
                durationMs = (System.nanoTime() - startedAtNs) / 1_000_000L,
            )
            result
        } catch (exception: Exception) {
            Log.w(TAG, "Kamereon indisponible : ${exception.message}")
            snapshot.copy(details = cachedDetails)
        }
    }

    private fun logCadence(
        mode: TelemetryFetchMode,
        batteryTelemetry: BatteryTelemetry?,
        locationTelemetry: LocationTelemetry?,
        cockpitUpdatedAt: Instant?,
        durationMs: Long,
    ) {
        val modeLabel = when (mode) {
            TelemetryFetchMode.FULL -> "full"
            TelemetryFetchMode.LIGHTWEIGHT -> "light"
            TelemetryFetchMode.BATTERY_ONLY -> "battery"
        }
        val line = "cadence mode=$modeLabel durationMs=$durationMs" +
            " batteryPct=${batteryTelemetry?.levelPct ?: "-"}" +
            " batteryUpdatedAt=${batteryTelemetry?.updatedAt ?: "-"}" +
            " chargingStatusUpdatedAt=${batteryTelemetry?.chargingStatusUpdatedAt ?: "-"}" +
            " cockpitUpdatedAt=${cockpitUpdatedAt ?: "-"}" +
            " locationUpdatedAt=${locationTelemetry?.updatedAt ?: "-"}"
        Log.d(TAG, line)
        runCatching {
            val file = File(appContext.filesDir, "kamereon_cadence.log")
            if (file.exists() && file.length() > MAX_CADENCE_LOG_BYTES) file.delete()
            file.appendText("${Clock.System.now()} $line\n")
        }
    }

    fun resetSessionCache() {
        accountId = null
        vin = null
        cachedDetails = null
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

    suspend fun runDiagnostic(): List<KamereonEndpointDiagnostic> {
        val credentials = secureTokenStore.loadCredentials()
        if (!credentials.isConfigured) {
            error("Identifiants Renault incomplets (à renseigner dans Réglages)")
        }
        val jwt = ensureJwt(credentials)
        val (account, vehicleVin) = ensureVehicleIds(jwt, credentials)

        val commerce = "${credentials.kamereonUrl}/commerce/v1/accounts/$account"
        val kca = "$commerce/kamereon/kca/car-adapter"
        val kcm = "$commerce/kamereon/kcm"
        val endpoints = listOf(
            DiagEndpoint("vehicles", "$commerce/vehicles"),
            DiagEndpoint("details", "$commerce/vehicles/$vehicleVin/details"),
            DiagEndpoint(
                "contracts",
                "$commerce/vehicles/$vehicleVin/contracts",
                mapOf(
                    "locale" to "fr_FR",
                    "brand" to "RENAULT",
                    "connectedServicesContracts" to "true",
                    "warranty" to "true",
                    "warrantyMaintenanceContracts" to "true",
                ),
            ),
            DiagEndpoint("alerts", "$commerce/kamereon/vehicles/$vehicleVin/alerts"),
            DiagEndpoint("battery-status-v2", "$kca/v2/cars/$vehicleVin/battery-status"),
            DiagEndpoint("cockpit-v2", "$kca/v2/cars/$vehicleVin/cockpit"),
            DiagEndpoint("cockpit-v1", "$kca/v1/cars/$vehicleVin/cockpit"),
            DiagEndpoint("location", "$kca/v1/cars/$vehicleVin/location"),
            DiagEndpoint("hvac-status", "$kca/v1/cars/$vehicleVin/hvac-status"),
            DiagEndpoint("lock-status", "$kca/v1/cars/$vehicleVin/lock-status"),
            DiagEndpoint("pressure", "$kca/v1/cars/$vehicleVin/pressure"),
            DiagEndpoint("res-state", "$kca/v1/cars/$vehicleVin/res-state"),
            DiagEndpoint("charge-mode", "$kca/v1/cars/$vehicleVin/charge-mode"),
            DiagEndpoint("charge-schedule", "$kca/v1/cars/$vehicleVin/charge-schedule"),
            DiagEndpoint("charging-settings", "$kca/v1/cars/$vehicleVin/charging-settings"),
            DiagEndpoint("charge-history", "$kca/v1/cars/$vehicleVin/charge-history"),
            DiagEndpoint("charges", "$kca/v1/cars/$vehicleVin/charges"),
            DiagEndpoint("hvac-settings", "$kca/v1/cars/$vehicleVin/hvac-settings"),
            DiagEndpoint("hvac-history", "$kca/v1/cars/$vehicleVin/hvac-history"),
            DiagEndpoint("hvac-sessions", "$kca/v1/cars/$vehicleVin/hvac-sessions"),
            DiagEndpoint("notification-settings", "$kca/v1/cars/$vehicleVin/notification-settings"),
            DiagEndpoint("kcm-ev-settings", "$kcm/v1/vehicles/$vehicleVin/ev/settings"),
            DiagEndpoint("kcm-ev-soc-levels", "$kcm/v1/vehicles/$vehicleVin/ev/soc-levels"),
            DiagEndpoint("kcm-ev-soc-level", "$kcm/v1/vehicles/$vehicleVin/ev/soc-level"),
        )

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

    private data class DiagEndpoint(
        val name: String,
        val url: String,
        val params: Map<String, String> = emptyMap(),
    )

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

    private fun parseInstant(raw: String?): Instant? =
        raw?.takeIf { it.isNotBlank() }?.let { value ->
            runCatching { Instant.parse(value) }.getOrNull()
        }

    private companion object {
        const val TAG = "KamereonTelemetry"
        const val ACTIVE_POLL_INTERVAL_MS = 30_000L
        const val TRIP_WAKE_CHECK_INTERVAL_MS = 15_000L
        const val MAX_CADENCE_LOG_BYTES = 100_000L
        const val JWT_LIFETIME_MS = 14 * 60_000L
        const val GIGYA_LOCKED_OUT_CODE = 403042
        const val LOCKOUT_COOLDOWN_MS = 30 * 60_000L
        const val GENERIC_FAILURE_COOLDOWN_MS = 60_000L
    }
}
