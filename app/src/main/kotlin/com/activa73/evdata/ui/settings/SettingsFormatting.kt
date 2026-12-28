package com.activa73.evdata.ui.settings

import java.util.Locale
import kotlin.math.ceil

internal fun parseTariffRate(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

internal fun formatTariffRate(value: Double): String =
    String.format(Locale.FRENCH, "%.2f", value)

/**
 * Formate un délai de reprise OBD en durée lisible (« 45 s », « 1 min 30 s »).
 * Retourne `null` si aucun délai n'est fourni. À appeler directement sur
 * l'état émis par le superviseur, sans ticker ni recomposition par milliseconde.
 */
internal fun formatObdRetryDelay(retryAfterMs: Long?): String? {
    if (retryAfterMs == null || retryAfterMs <= 0L) return null
    val totalSeconds = ceil(retryAfterMs / 1000.0).toLong().coerceAtLeast(1L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return when {
        minutes == 0L -> "$seconds s"
        seconds == 0L -> "$minutes min"
        else -> "$minutes min $seconds s"
    }
}
