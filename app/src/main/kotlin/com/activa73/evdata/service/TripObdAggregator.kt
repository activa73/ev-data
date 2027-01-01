package com.activa73.evdata.service

import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.hasMeasurement

/**
 * Accumule les mesures OBD utiles pendant un trajet :
 * - intégration de la puissance pack (`DB 9005 × DB 9284`) pour l'énergie ;
 * - vitesse (`DA 01F0`) pour moyenne/max ;
 * - odomètre (`DA F4A6`) pour corriger/compléter la distance GPS.
 *
 * Ne conserve aucun champ OBD brut hors de ce périmètre.
 */
class TripObdAggregator {
    private var lastPowerKw: Double? = null
    private var lastPowerTimestampMs: Long? = null
    private var energySegments: Int = 0
    private var latestPowerKw: Double? = null
    private var latestPowerTimestampMs: Long? = null

    private var speedSumKmh: Double = 0.0
    private var speedSamples: Int = 0
    private var maxObdSpeedKmh: Double? = null

    private var odometerStartKm: Double? = null
    private var odometerLastKm: Double? = null

    var consumedEnergyKwh: Double = 0.0
        private set
    var regeneratedEnergyKwh: Double = 0.0
        private set
    var recordedSamples: Int = 0
        private set

    val hasEnergyIntegration: Boolean get() = energySegments > 0
    val averageSpeedKmh: Double? get() = if (speedSamples > 0) speedSumKmh / speedSamples else null
    val maxSpeedKmh: Double? get() = maxObdSpeedKmh

    fun reset() {
        lastPowerKw = null
        lastPowerTimestampMs = null
        energySegments = 0
        latestPowerKw = null
        latestPowerTimestampMs = null
        speedSumKmh = 0.0
        speedSamples = 0
        maxObdSpeedKmh = null
        odometerStartKm = null
        odometerLastKm = null
        consumedEnergyKwh = 0.0
        regeneratedEnergyKwh = 0.0
        recordedSamples = 0
    }

    fun record(snapshot: TelemetrySnapshot?) {
        val obd = snapshot?.obd ?: return
        if (!obd.hasMeasurement()) return
        recordedSamples++
        val timestampMs = snapshot.timestamp.toEpochMilliseconds()

        obd.speedKmh
            ?.takeIf { it.isFinite() && it >= 0.0 }
            ?.let { speed ->
                speedSumKmh += speed
                speedSamples++
                maxObdSpeedKmh = maxOf(maxObdSpeedKmh ?: speed, speed)
            }

        obd.odometerKm
            ?.takeIf { it.isFinite() && it >= 0.0 }
            ?.let { odometer ->
                if (odometerStartKm == null) odometerStartKm = odometer
                if (odometerLastKm == null || odometer >= odometerLastKm!!) {
                    odometerLastKm = odometer
                }
            }

        obd.packPowerKw?.takeIf { it.isFinite() }?.let { powerKw ->
            val previousPower = lastPowerKw
            val previousTimestamp = lastPowerTimestampMs
            if (previousPower != null && previousTimestamp != null) {
                val dtSec = (timestampMs - previousTimestamp) / 1_000.0
                if (dtSec >= MIN_SEGMENT_SEC && dtSec <= MAX_SEGMENT_SEC) {
                    val averagePowerKw = (previousPower + powerKw) / 2.0
                    if (averagePowerKw >= 0.0) {
                        consumedEnergyKwh += averagePowerKw * dtSec / 3_600.0
                    } else {
                        regeneratedEnergyKwh += -averagePowerKw * dtSec / 3_600.0
                    }
                    energySegments++
                }
            }
            lastPowerKw = powerKw
            lastPowerTimestampMs = timestampMs
            latestPowerKw = powerKw
            latestPowerTimestampMs = timestampMs
        }
    }

    fun freshPowerKw(nowMs: Long, maxAgeMs: Long): Double? {
        val power = latestPowerKw ?: return null
        val timestamp = latestPowerTimestampMs ?: return null
        val ageMs = nowMs - timestamp
        return power.takeIf { ageMs in 0..maxAgeMs }
    }

    /**
     * Utilise le delta d'odomètre en priorité s'il est cohérent avec la distance GPS
     * (ou si le GPS n'a rien mesuré), sinon conserve la distance GPS.
     */
    fun distanceKm(gpsDistanceKm: Double): Double {
        val start = odometerStartKm ?: return gpsDistanceKm
        val end = odometerLastKm ?: return gpsDistanceKm
        val odometerDelta = end - start
        if (odometerDelta <= 0.0) return gpsDistanceKm
        if (gpsDistanceKm <= MIN_GPS_DISTANCE_KM) return odometerDelta
        return if (
            odometerDelta >= gpsDistanceKm * MIN_ODOMETER_RATIO &&
            odometerDelta <= gpsDistanceKm * MAX_ODOMETER_RATIO
        ) {
            odometerDelta
        } else {
            gpsDistanceKm
        }
    }

    companion object {
        private const val MIN_SEGMENT_SEC = 1.0
        private const val MAX_SEGMENT_SEC = 120.0
        private const val MIN_GPS_DISTANCE_KM = 0.05
        private const val MIN_ODOMETER_RATIO = 0.98
        private const val MAX_ODOMETER_RATIO = 1.5
    }
}
