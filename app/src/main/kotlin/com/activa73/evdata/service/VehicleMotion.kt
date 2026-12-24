package com.activa73.evdata.service

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.util.Geo

internal const val CAR_FALLBACK_MIN_SPEED_KMH = 10.0
internal const val BLUETOOTH_DISCONNECT_CONFIRM_MS = 60_000L
internal const val TELEMETRY_MOTION_FRESH_MS = 90_000L
internal const val VEHICLE_MOVING_SPEED_KMH = 3.0
internal const val VEHICLE_ODOMETER_DELTA_KM = 0.02
internal const val VEHICLE_GPS_DELTA_M = 30.0

internal data class VehicleMotionTrackerState(
    val lastOdometerKm: Double? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastMoving: Boolean? = null,
    val lastUpdatedAtMs: Long? = null,
)

internal data class VehicleMotionUpdate(
    val state: VehicleMotionTrackerState,
    val moving: Boolean?,
    val updatedAtMs: Long?,
)

/** Calcule le mouvement véhicule à partir de l'évolution odomètre / GPS / vitesse Kamereon. */
internal fun trackVehicleMotion(
    state: VehicleMotionTrackerState,
    snapshot: TelemetrySnapshot,
    nowMs: Long,
): VehicleMotionUpdate {
    val movingBySpeed = snapshot.speedKmh?.let { it > VEHICLE_MOVING_SPEED_KMH } ?: false
    val movingByOdometer = snapshot.odometerKm?.let { current ->
        state.lastOdometerKm?.let { previous -> current - previous > VEHICLE_ODOMETER_DELTA_KM }
    } ?: false
    val movingByGps = if (
        snapshot.latitude != null && snapshot.longitude != null &&
        state.lastLatitude != null && state.lastLongitude != null
    ) {
        Geo.distanceMeters(
            snapshot.latitude,
            snapshot.longitude,
            state.lastLatitude,
            state.lastLongitude,
        ) > VEHICLE_GPS_DELTA_M
    } else {
        false
    }
    val hasMeasurement = snapshot.speedKmh != null ||
        (snapshot.odometerKm != null && state.lastOdometerKm != null) ||
        (snapshot.latitude != null && snapshot.longitude != null &&
            state.lastLatitude != null && state.lastLongitude != null)
    val moving = if (!hasMeasurement) {
        null
    } else if (snapshot.chargingStatus == ChargingStatus.CHARGING) {
        false
    } else {
        movingBySpeed || movingByOdometer || movingByGps
    }

    val nextState = state.copy(
        lastOdometerKm = snapshot.odometerKm ?: state.lastOdometerKm,
        lastLatitude = snapshot.latitude ?: state.lastLatitude,
        lastLongitude = snapshot.longitude ?: state.lastLongitude,
        lastMoving = moving ?: state.lastMoving,
        lastUpdatedAtMs = if (moving != null) nowMs else state.lastUpdatedAtMs,
    )
    return VehicleMotionUpdate(
        state = nextState,
        moving = nextState.lastMoving,
        updatedAtMs = nextState.lastUpdatedAtMs,
    )
}

internal data class TraceDecision(
    val carMoving: Boolean,
    val recordTrace: Boolean,
)

/**
 * Décide si la trace GPS doit être enregistrée.
 * En auto : le Bluetooth déconnecté gèle la trace, la télémétrie récente prime,
 * sinon le GPS téléphone doit dépasser le seuil voiture (et non piéton).
 * En manuel : le comportement GPS existant est conservé sans arrêt automatique.
 */
internal fun decideTraceRecording(
    autoStarted: Boolean,
    bluetoothDisconnected: Boolean,
    gps: TripMovementAssessment,
    telemetryMoving: Boolean?,
    telemetryAgeMs: Long?,
): TraceDecision {
    if (!autoStarted) {
        return TraceDecision(carMoving = gps.moving, recordTrace = gps.moving)
    }
    if (bluetoothDisconnected) {
        return TraceDecision(carMoving = false, recordTrace = false)
    }
    val telemetryFresh = telemetryMoving != null &&
        telemetryAgeMs != null &&
        telemetryAgeMs in 0..TELEMETRY_MOTION_FRESH_MS
    val carMoving = if (telemetryFresh) {
        telemetryMoving == true
    } else {
        gps.speedKmh >= CAR_FALLBACK_MIN_SPEED_KMH
    }
    return TraceDecision(carMoving = carMoving, recordTrace = carMoving)
}
