package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.TripPoint

enum class MapMode { VITESSE, DENIVELE, CONSO }

/** Palette pure (sans dépendance Android) pour les 3 modes de la LineLayer GeoJSON. */
object MapStylePalette {
    const val SPEED_LOW = "#2E7D32"
    const val SPEED_MID = "#FBC02D"
    const val SPEED_HIGH = "#EF6C00"
    const val SPEED_MAX = "#C62828"
    const val ELEV_LOW = "#1565C0"
    const val ELEV_MID = "#2E7D32"
    const val ELEV_HIGH = "#8D6E63"
    const val ELEV_TOP = "#B71C1C"
    const val CONSO_POSITIVE = "#C62828"
    const val CONSO_REGEN = "#00A878"
    const val CONSO_NEUTRAL = "#757575"

    fun segmentColor(
        start: TripPoint,
        end: TripPoint,
        mode: MapMode,
        minAltitude: Double,
        maxAltitude: Double,
    ): String = when (mode) {
        MapMode.VITESSE -> speedColor((start.speedKmh + end.speedKmh) / 2.0)
        MapMode.DENIVELE -> elevationColor(end.altitudeMeters, minAltitude, maxAltitude)
        MapMode.CONSO -> powerColor(end.powerKw)
    }

    fun speedColor(speedKmh: Double): String = when {
        speedKmh < 50.0 -> SPEED_LOW
        speedKmh <= 90.0 -> SPEED_MID
        speedKmh <= 110.0 -> SPEED_HIGH
        else -> SPEED_MAX
    }

    fun elevationColor(altitude: Double?, minAltitude: Double, maxAltitude: Double): String {
        if (altitude == null || maxAltitude <= minAltitude) return ELEV_LOW
        val fraction = ((altitude - minAltitude) / (maxAltitude - minAltitude)).coerceIn(0.0, 1.0)
        return when {
            fraction < 0.25 -> ELEV_LOW
            fraction < 0.5 -> ELEV_MID
            fraction < 0.75 -> ELEV_HIGH
            else -> ELEV_TOP
        }
    }

    fun powerColor(powerKw: Double?): String = when {
        powerKw == null -> CONSO_NEUTRAL
        powerKw < -0.5 -> CONSO_REGEN
        powerKw > 0.5 -> CONSO_POSITIVE
        else -> CONSO_NEUTRAL
    }

    fun modeLabel(mode: MapMode): String = when (mode) {
        MapMode.VITESSE -> "Vitesse"
        MapMode.DENIVELE -> "Dénivelé"
        MapMode.CONSO -> "Conso / Regen"
    }
}
