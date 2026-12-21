package com.r5companion.data.telemetry

import com.r5companion.domain.model.ChargingStatus
import com.r5companion.domain.model.HvacStatus
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.datetime.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** Provider par défaut : simule un VE à partir du VehicleSpecs actif, sans identifiants Renault. */
@Singleton
class MockTelemetryProvider @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : TelemetryProvider {

    private var tick = 0L
    private var batteryPct = 78
    private var odometerKm = 12_480.0
    private var latitude = 48.85
    private var longitude = 2.35

    override fun observeTelemetry(): Flow<TelemetrySnapshot> = flow {
        while (true) {
            emit(buildSnapshot())
            delay(3_000)
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun currentTelemetry(): TelemetrySnapshot = buildSnapshot()

    private suspend fun buildSnapshot(): TelemetrySnapshot {
        val specs = settingsRepository.activeProfile()
        val t = tick++
        val phase = t % 30L
        val driving = phase < 18L
        val charging = phase in 18L..23L

        batteryPct = when {
            charging -> (batteryPct + 2).coerceAtMost(100)
            driving -> (batteryPct - 1).coerceAtLeast(5)
            else -> batteryPct
        }

        val speedKmh = if (driving) 25.0 + (t % 5L) * 10.0 else 0.0
        if (driving) {
            odometerKm += 0.05
            latitude += 0.0001
            longitude += 0.0001
        }

        return TelemetrySnapshot(
            timestamp = Clock.System.now(),
            batteryPct = batteryPct,
            rangeKm = specs.batteryCapacityKwh * batteryPct / 100.0 * 6.0,
            odometerKm = odometerKm,
            speedKmh = speedKmh,
            chargingStatus = if (charging) ChargingStatus.CHARGING else ChargingStatus.IDLE,
            chargingPowerKw = if (charging) specs.maxTractionPowerKw.coerceAtMost(22.0) else null,
            latitude = latitude,
            longitude = longitude,
            hvacStatus = if (t % 7L == 0L) HvacStatus.UNKNOWN else HvacStatus.OFF,
            source = TelemetrySource.MOCK,
        )
    }
}
