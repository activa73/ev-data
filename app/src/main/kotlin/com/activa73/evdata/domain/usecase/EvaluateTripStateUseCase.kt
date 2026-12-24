package com.activa73.evdata.domain.usecase

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.util.Geo
import javax.inject.Inject

enum class TripDetectionDecision { START, STOP, NONE }

data class TripDetectionState(
    val lastOdometerKm: Double? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastTimestampMs: Long? = null,
    val lastMovingTimestampMs: Long? = null,
)

data class TripDetectionEvaluation(
    val moving: Boolean,
    val decision: TripDetectionDecision,
    val state: TripDetectionState,
)

/**
 * Démarre un trajet dès que les données véhicule indiquent un déplacement
 * (vitesse, odomètre ou GPS) et l'arrête après le timeout d'immobilité.
 */
class EvaluateTripStateUseCase @Inject constructor() {

    operator fun invoke(
        snapshot: TelemetrySnapshot,
        state: TripDetectionState,
        activeTrip: Boolean,
        idleTimeoutMs: Long,
        autoRecording: Boolean = true,
    ): TripDetectionEvaluation {
        val nowMs = snapshot.timestamp.toEpochMilliseconds()
        val charging = snapshot.chargingStatus == ChargingStatus.CHARGING

        val movingBySpeed = snapshot.speedKmh?.let { it > MOVING_SPEED_KMH } ?: false
        val movingByOdometer = snapshot.odometerKm?.let { current ->
            state.lastOdometerKm?.let { previous -> current - previous > ODOMETER_DELTA_KM }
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
            ) > GPS_DELTA_M
        } else {
            false
        }

        val moving = !charging && (movingBySpeed || movingByOdometer || movingByGps)

        val lastMovingTimestampMs = if (moving) nowMs else state.lastMovingTimestampMs
        val stoppedForMs = if (!moving) nowMs - (lastMovingTimestampMs ?: nowMs) else 0L

        val decision = when {
            moving && !activeTrip -> TripDetectionDecision.START
            !moving && activeTrip && autoRecording && stoppedForMs >= idleTimeoutMs ->
                TripDetectionDecision.STOP
            else -> TripDetectionDecision.NONE
        }

        val newState = TripDetectionState(
            lastOdometerKm = snapshot.odometerKm ?: state.lastOdometerKm,
            lastLatitude = snapshot.latitude ?: state.lastLatitude,
            lastLongitude = snapshot.longitude ?: state.lastLongitude,
            lastTimestampMs = nowMs,
            lastMovingTimestampMs = lastMovingTimestampMs,
        )

        return TripDetectionEvaluation(
            moving = moving,
            decision = decision,
            state = newState,
        )
    }

    companion object {
        const val MOVING_SPEED_KMH = 3.0
        const val ODOMETER_DELTA_KM = 0.02
        const val GPS_DELTA_M = 30.0
    }
}
