package com.activa73.evdata.domain.model

import kotlinx.datetime.Instant

enum class TelemetrySource { MOCK, KAMEREON, MQTT, OBD }

/** Périmètre des endpoints à interroger selon le contexte. */
enum class TelemetryFetchMode { FULL, LIGHTWEIGHT, BATTERY_ONLY }

enum class ChargingStatus { IDLE, CHARGING, COMPLETE, UNKNOWN }

enum class HvacStatus { OFF, ON, UNKNOWN }

/** Toutes les propriétés véhicule sont nullables : Kamereon peut être incomplet. */
data class TelemetrySnapshot(
    val timestamp: Instant,
    val batteryPct: Int? = null,
    val rangeKm: Double? = null,
    val odometerKm: Double? = null,
    val speedKmh: Double? = null,
    val chargingStatus: ChargingStatus = ChargingStatus.UNKNOWN,
    val chargingPowerKw: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val hvacStatus: HvacStatus = HvacStatus.UNKNOWN,
    val details: VehicleTelemetryDetails? = null,
    val source: TelemetrySource = TelemetrySource.MOCK,
    val obd: ObdTelemetry? = null,
)
