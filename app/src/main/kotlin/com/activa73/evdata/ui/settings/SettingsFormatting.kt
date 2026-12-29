package com.activa73.evdata.ui.settings

import com.activa73.evdata.data.telemetry.obd.ObdConnectionIssue
import com.activa73.evdata.data.telemetry.obd.ObdConnectionStatus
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

internal fun formatObdConnectionStatus(status: ObdConnectionStatus): String = when (status) {
    ObdConnectionStatus.DISCONNECTED -> "Déconnecté"
    ObdConnectionStatus.CONNECTING -> "Connexion en cours"
    ObdConnectionStatus.CONNECTED -> "Connecté"
    ObdConnectionStatus.OCCUPIED -> "Occupé par un autre appareil"
    ObdConnectionStatus.UNAVAILABLE -> "Indisponible"
}

internal fun formatObdConnectionIssue(issue: ObdConnectionIssue): String? = when (issue) {
    ObdConnectionIssue.NONE -> null
    ObdConnectionIssue.DEVICE_NOT_FOUND -> "Dongle OBD introuvable"
    ObdConnectionIssue.CONNECT_FAILED -> "Échec de connexion au dongle OBD"
    ObdConnectionIssue.OCCUPIED -> "Dongle OBD occupé par un autre appareil"
    ObdConnectionIssue.BACKOFF -> "Reconnexion OBD différée"
    ObdConnectionIssue.CIRCUIT_OPEN -> "Circuit OBD ouvert après plusieurs échecs"
    ObdConnectionIssue.PERMISSION_DENIED -> "Permission Bluetooth manquante"
    ObdConnectionIssue.BLUETOOTH_DISABLED -> "Bluetooth désactivé"
    ObdConnectionIssue.TIMEOUT -> "Délai OBD dépassé"
    ObdConnectionIssue.IO_ERROR -> "Erreur d'entrée/sortie Bluetooth"
    ObdConnectionIssue.PROTOCOL_ERROR -> "Réponse ELM327 invalide"
    ObdConnectionIssue.CAPTURE_ACTIVE -> "Capture OBD en cours"
}
