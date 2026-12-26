package com.activa73.evdata.service

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.util.Geo

internal const val CAR_FALLBACK_MIN_SPEED_KMH = 10.0
internal const val BLUETOOTH_DISCONNECT_CONFIRM_MS = 60_000L
internal const val TELEMETRY_MOTION_FRESH_MS = 90_000L
internal const val VEHICLE_MOVING_SPEED_KMH = 3.0
internal const val VEHICLE_ODOMETER_DELTA_KM = 0.02
internal const val VEHICLE_GPS_DELTA_M = 30.0

internal data class VehicleMotionTrackerState(
    val lastOdometerKm: Double? = null,
    val lastOdometerAtMs: Long? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastLocationAtMs: Long? = null,
    val lastSpeedKmh: Double? = null,
    val lastSpeedAtMs: Long? = null,
    val lastMoving: Boolean? = null,
    val lastUpdatedAtMs: Long? = null,
)

internal data class VehicleMotionUpdate(
    val state: VehicleMotionTrackerState,
    val moving: Boolean?,
    val updatedAtMs: Long?,
)

private fun latestNonNull(first: Long?, second: Long?): Long? = when {
    first == null -> second
    second == null -> first
    else -> maxOf(first, second)
}

private fun odometerDataAtMs(snapshot: TelemetrySnapshot): Long? =
    if (snapshot.source == TelemetrySource.KAMEREON) {
        snapshot.details?.cockpitUpdatedAt?.toEpochMilliseconds()
    } else {
        snapshot.timestamp.toEpochMilliseconds()
    }

private fun locationDataAtMs(snapshot: TelemetrySnapshot): Long? =
    if (snapshot.source == TelemetrySource.KAMEREON) {
        snapshot.details?.location?.updatedAt?.toEpochMilliseconds()
    } else {
        snapshot.timestamp.toEpochMilliseconds()
    }

private fun speedDataAtMs(snapshot: TelemetrySnapshot): Long? =
    if (snapshot.source == TelemetrySource.KAMEREON) {
        snapshot.details?.cockpitUpdatedAt?.toEpochMilliseconds()
    } else {
        snapshot.timestamp.toEpochMilliseconds()
    }

/**
 * Calcule le mouvement véhicule à partir de l'évolution odomètre / GPS / vitesse.
 * L'horodatage de fraîcheur est celui de la donnée véhicule, jamais l'heure de lecture :
 * un snapshot Kamereon en cache ne renouvelle donc pas artificiellement la télémétrie.
 */
@Suppress("UNUSED_PARAMETER")
internal fun trackVehicleMotion(
    state: VehicleMotionTrackerState,
    snapshot: TelemetrySnapshot,
    nowMs: Long,
): VehicleMotionUpdate {
    val speed = snapshot.speedKmh
    val speedAt = speedDataAtMs(snapshot)
    val odometer = snapshot.odometerKm
    val odometerAt = odometerDataAtMs(snapshot)
    val latitude = snapshot.latitude
    val longitude = snapshot.longitude
    val locationAt = locationDataAtMs(snapshot)

    val speedObservationNew = speed != null && (
        state.lastSpeedKmh == null ||
            speed != state.lastSpeedKmh ||
            (speedAt != null && speedAt > (state.lastSpeedAtMs ?: Long.MIN_VALUE))
        )
    val odometerObservationNew = odometer != null && state.lastOdometerKm != null && (
        odometer != state.lastOdometerKm ||
            (odometerAt != null && odometerAt > (state.lastOdometerAtMs ?: Long.MIN_VALUE))
        )
    val locationObservationNew = latitude != null && longitude != null &&
        state.lastLatitude != null && state.lastLongitude != null && (
        latitude != state.lastLatitude ||
            longitude != state.lastLongitude ||
            (locationAt != null && locationAt > (state.lastLocationAtMs ?: Long.MIN_VALUE))
        )

    val movingBySpeed = speed?.let { it > VEHICLE_MOVING_SPEED_KMH } ?: false
    val movingByOdometer = if (odometer != null && state.lastOdometerKm != null) {
        odometer - state.lastOdometerKm > VEHICLE_ODOMETER_DELTA_KM
    } else {
        false
    }
    val movingByGps = if (
        latitude != null && longitude != null &&
        state.lastLatitude != null && state.lastLongitude != null
    ) {
        Geo.distanceMeters(
            latitude,
            longitude,
            state.lastLatitude,
            state.lastLongitude,
        ) > VEHICLE_GPS_DELTA_M
    } else {
        false
    }

    val hasNewObservation = speedObservationNew ||
        odometerObservationNew ||
        locationObservationNew
    val observationTimes = buildList {
        if (speedObservationNew) add(speedAt)
        if (odometerObservationNew) add(odometerAt)
        if (locationObservationNew) add(locationAt)
    }
    val observationAtMs = observationTimes.filterNotNull().maxOrNull()
    val moving = when {
        !hasNewObservation -> state.lastMoving
        snapshot.chargingStatus == ChargingStatus.CHARGING -> false
        else -> movingBySpeed || movingByOdometer || movingByGps
    }
    val acceptsObservation = hasNewObservation && (
        observationAtMs == null ||
            state.lastUpdatedAtMs == null ||
            observationAtMs > state.lastUpdatedAtMs
        )
    val nextState = state.copy(
        lastOdometerKm = odometer ?: state.lastOdometerKm,
        lastOdometerAtMs = latestNonNull(state.lastOdometerAtMs, odometerAt),
        lastLatitude = latitude ?: state.lastLatitude,
        lastLongitude = longitude ?: state.lastLongitude,
        lastLocationAtMs = latestNonNull(state.lastLocationAtMs, locationAt),
        lastSpeedKmh = speed ?: state.lastSpeedKmh,
        lastSpeedAtMs = latestNonNull(state.lastSpeedAtMs, speedAt),
        lastMoving = if (acceptsObservation) moving else state.lastMoving,
        lastUpdatedAtMs = if (acceptsObservation && observationAtMs != null) {
            latestNonNull(state.lastUpdatedAtMs, observationAtMs)
        } else {
            state.lastUpdatedAtMs
        },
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
 * En auto : une télémétrie fraîche en mouvement autorise aussi les manœuvres lentes,
 * mais une télémétrie stationnaire ou en cache ne bloque jamais un GPS clairement en mouvement.
 * En manuel : le comportement GPS existant est conservé sans arrêt automatique.
 */
internal fun decideTraceRecording(
    autoStarted: Boolean,
    gps: TripMovementAssessment,
    telemetryMoving: Boolean?,
    telemetryAgeMs: Long?,
): TraceDecision {
    if (!autoStarted) {
        return TraceDecision(carMoving = gps.moving, recordTrace = gps.moving)
    }
    val telemetryFresh = telemetryMoving != null &&
        telemetryAgeMs != null &&
        telemetryAgeMs in 0..TELEMETRY_MOTION_FRESH_MS
    val telemetryDriving = telemetryFresh && telemetryMoving == true
    val gpsDriving = gps.moving && gps.speedKmh >= CAR_FALLBACK_MIN_SPEED_KMH
    val carMoving = telemetryDriving || gpsDriving
    return TraceDecision(carMoving = carMoving, recordTrace = carMoving)
}
