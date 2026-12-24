package com.activa73.evdata.data.telemetry

import com.activa73.evdata.domain.model.BatteryTelemetry
import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.HvacStatus
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.VehicleTelemetryDetails
import com.activa73.evdata.domain.repository.SettingsRepository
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

    override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot = buildSnapshot()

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

        val chargingPowerKw = if (charging) specs.maxTractionPowerKw.coerceAtMost(22.0) else null
        val remainingTimeMin = if (charging && chargingPowerKw != null && chargingPowerKw > 0.0) {
            val remainingEnergyKwh = specs.batteryCapacityKwh * (100 - batteryPct) / 100.0
            ((remainingEnergyKwh / chargingPowerKw) * 60.0).toInt().coerceAtLeast(1)
        } else {
            null
        }

        return TelemetrySnapshot(
            timestamp = Clock.System.now(),
            batteryPct = batteryPct,
            rangeKm = specs.batteryCapacityKwh * batteryPct / 100.0 * 6.0,
            odometerKm = odometerKm,
            speedKmh = speedKmh,
            chargingStatus = if (charging) ChargingStatus.CHARGING else ChargingStatus.IDLE,
            chargingPowerKw = chargingPowerKw,
            latitude = latitude,
            longitude = longitude,
            hvacStatus = if (t % 7L == 0L) HvacStatus.UNKNOWN else HvacStatus.OFF,
            source = TelemetrySource.MOCK,
            details = if (remainingTimeMin != null) {
                VehicleTelemetryDetails(
                    battery = BatteryTelemetry(
                        levelPct = batteryPct,
                        chargingPowerKw = chargingPowerKw,
                        chargingRemainingTimeMin = remainingTimeMin,
                    ),
                )
            } else {
                null
            },
        )
    }
}
