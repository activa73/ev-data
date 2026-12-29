package com.activa73.evdata.ui.trips

import com.activa73.evdata.domain.model.TripPoint
import kotlin.math.roundToInt

enum class MapMode { VITESSE, DENIVELE, CONSO }

/** Palette pure (sans dépendance Android) pour les 3 modes de la LineLayer GeoJSON. */
object MapStylePalette {
    val SPEED_COLORS = listOf(
        "#1B9E4B",
        "#4CAF50",
        "#7CB342",
        "#A5D63A",
        "#CDDC39",
        "#E6D92E",
        "#FDD835",
        "#FBC02D",
        "#F9A825",
        "#F57C00",
        "#E64A19",
        "#C62828",
    )
    val ELEV_COLORS = listOf(
        "#1565C0",
        "#1E88E5",
        "#00ACC1",
        "#26A69A",
        "#2E7D32",
        "#43A047",
        "#7CB342",
        "#C0CA33",
        "#FDD835",
        "#FB8C00",
        "#8D6E63",
        "#B71C1C",
    )
    const val CONSO_POSITIVE = "#C62828"
    const val CONSO_REGEN = "#00A878"
    const val CONSO_NEUTRAL = "#1E88E5"

    fun segmentColor(
        start: TripPoint,
        end: TripPoint,
        mode: MapMode,
        minAltitude: Double,
        maxAltitude: Double,
        minSpeedKmh: Double = 0.0,
        maxSpeedKmh: Double = 130.0,
    ): String = when (mode) {
        MapMode.VITESSE -> speedColor(
            speedKmh = (start.speedKmh + end.speedKmh) / 2.0,
            minSpeedKmh = minSpeedKmh,
            maxSpeedKmh = maxSpeedKmh,
        )
        MapMode.DENIVELE -> elevationColor(end.altitudeMeters, minAltitude, maxAltitude)
        MapMode.CONSO -> powerColor(end.powerKw)
    }

    fun speedColor(
        speedKmh: Double,
        minSpeedKmh: Double = 0.0,
        maxSpeedKmh: Double = 130.0,
    ): String {
        if (!speedKmh.isFinite()) return SPEED_COLORS.first()
        val fraction = if (
            minSpeedKmh.isFinite() &&
            maxSpeedKmh.isFinite() &&
            maxSpeedKmh > minSpeedKmh
        ) {
            ((speedKmh - minSpeedKmh) / (maxSpeedKmh - minSpeedKmh))
                .coerceIn(0.0, 1.0)
                .toFloat()
        } else {
            (speedKmh / 130.0).coerceIn(0.0, 1.0).toFloat()
        }
        return gradientColor(SPEED_COLORS, fraction)
    }

    fun elevationColor(altitude: Double?, minAltitude: Double, maxAltitude: Double): String {
        if (altitude == null || !altitude.isFinite() || maxAltitude <= minAltitude) {
            return ELEV_COLORS.first()
        }
        val fraction = ((altitude - minAltitude) / (maxAltitude - minAltitude))
            .coerceIn(0.0, 1.0)
            .toFloat()
        return gradientColor(ELEV_COLORS, fraction)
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

    private fun gradientColor(colors: List<String>, fraction: Float): String {
        val index = (fraction.coerceIn(0f, 1f) * (colors.size - 1)).roundToInt()
        return colors[index.coerceIn(0, colors.lastIndex)]
    }
}
