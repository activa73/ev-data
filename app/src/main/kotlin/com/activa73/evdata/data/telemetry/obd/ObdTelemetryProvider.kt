package com.activa73.evdata.data.telemetry.obd

import com.activa73.evdata.data.telemetry.TelemetryProvider
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Source OBD2 en lecture seule via le superviseur SPP unique.
 *
 * Chaque cycle interroge d'abord `DA 012C` (éveil) avant tout état dépendant,
 * puis choisit un profil de polling selon l'éveil et l'état de charge. Une
 * réponse `7F 22 xx`, `NO DATA` ou tronquée n'interrompt pas le cycle ; un
 * timeout passe par le backoff/circuit breaker du superviseur.
 */
@Singleton
class ObdTelemetryProvider(
    private val settingsRepository: SettingsRepository,
    private val supervisor: ObdConnectionSupervisor,
    private val nowProvider: () -> Instant,
    private val pollIntervalMs: Long,
) : TelemetryProvider, ObdConnectionGateway {

    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        supervisor: ObdConnectionSupervisor,
    ) : this(
        settingsRepository = settingsRepository,
        supervisor = supervisor,
        nowProvider = { Clock.System.now() },
        pollIntervalMs = DEFAULT_POLL_INTERVAL_MS,
    )

    private val driveCycle = AtomicLong(0L)

    override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
        while (currentCoroutineContext().isActive) {
            emit(pollOnce())
            delay(pollIntervalMs)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot = pollOnce()

    override val connectionState: StateFlow<ObdConnectionState> = supervisor.state

    override suspend fun resetCircuitBreaker() {
        supervisor.resetCircuitBreaker()
    }

    private suspend fun pollOnce(): TelemetrySnapshot {
        val settings = try {
            settingsRepository.settings.first()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return unavailable()
        }
        val obdRequested = settings.obdEnabled || settings.telemetrySource == TelemetrySource.OBD
        if (!obdRequested) return unavailable()
        val mac = settings.obdDeviceMacAddress?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            ?: return unavailable()
        val capacityKwh = runCatching { settingsRepository.activeProfile().batteryCapacityKwh }
            .getOrNull()

        return when (val result = supervisor.withConnection(mac) { session -> pollReadings(session) }) {
            is ObdSupervisorResult.Success -> snapshotFrom(result.value, capacityKwh)
            ObdSupervisorResult.Occupied -> unavailable()
            is ObdSupervisorResult.Unavailable -> unavailable()
        }
    }

    private suspend fun pollReadings(session: ObdElm327Session): Map<ObdDid, Double> {
        val values = LinkedHashMap<ObdDid, Double>()
        val attempted = mutableSetOf<ObdDid>()

        // 1. Toujours lire l'état d'éveil superviseur en premier.
        val wakePid = ObdPidRegistry.find(ObdEcu.DA, WAKE_DID) ?: return values
        attempted += wakePid.key
        val wakeValue = readPid(session, wakePid)
        if (wakeValue != null) values[wakePid.key] = wakeValue
        val wakeKnown = wakeValue != null &&
            wakeValue % 1.0 == 0.0 &&
            wakeValue.toInt() in setOf(0, 1, 3)

        // 2. État de charge seulement si l'éveil est connu (sinon le mapper neutralise).
        val chargingPid = ObdPidRegistry.find(ObdEcu.DA, CHARGING_DID)
        if (chargingPid != null) attempted += chargingPid.key
        val chargingValue = if (wakeKnown && chargingPid != null) {
            val value = readPid(session, chargingPid)
            if (value != null) values[chargingPid.key] = value
            value
        } else {
            null
        }

        val profileId = when {
            wakeKnown && chargingValue == 1.0 -> ObdPollingProfileId.CHARGE
            wakeKnown && (wakeValue?.toInt() == 1 || wakeValue?.toInt() == 3) ->
                if (driveCycle.getAndIncrement() % 2L == 0L) {
                    ObdPollingProfileId.DRIVE_FAST
                } else {
                    ObdPollingProfileId.DRIVE_SLOW
                }
            else -> ObdPollingProfileId.DRIVE_FAST
        }

        val profile = ObdPollingProfiles.build(profileId)
        for (group in profile.groups) {
            for (pid in group.pids) {
                if (pid.key in attempted) continue
                attempted += pid.key
                if (ObdPrivacyPolicy.isBlocked(pid.did)) continue
                val value = readPid(session, pid) ?: continue
                values[pid.key] = value
            }
        }
        return values
    }

    private suspend fun readPid(session: ObdElm327Session, pid: ObdPid): Double? {
        if (ObdPrivacyPolicy.isBlocked(pid.did)) return null
        val response = session.query(pid.ecu, pid.did)
        val data = response as? ObdUdsResponse.Data ?: return null
        return when (val decoded = ObdPidRegistry.decode(pid.ecu, pid.did, data.payload)) {
            is ObdDecodeResult.Decoded -> decoded.value
            is ObdDecodeResult.Rejected -> null
        }
    }

    private fun snapshotFrom(
        values: Map<ObdDid, Double>,
        batteryCapacityKwh: Double? = null,
    ): TelemetrySnapshot {
        val timestamp = nowProvider()
        if (values.isEmpty()) {
            return TelemetrySnapshot(timestamp = timestamp, source = TelemetrySource.OBD)
        }
        return ObdTelemetryMapper.toSnapshot(
            ObdTelemetryMapper.map(timestamp, values),
            batteryCapacityKwh = batteryCapacityKwh,
        ).copy(timestamp = timestamp)
    }

    private fun unavailable(): TelemetrySnapshot = TelemetrySnapshot(
        timestamp = nowProvider(),
        source = TelemetrySource.OBD,
    )

    companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 10_000L
        private const val WAKE_DID = 0x012C
        private const val CHARGING_DID = 0x3050
    }
}
