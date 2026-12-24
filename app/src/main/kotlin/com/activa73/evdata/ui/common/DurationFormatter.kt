package com.activa73.evdata.ui.common

/** Formate une durée en heures et minutes, ex. « 01:25 ». */
fun formatDurationHhMm(durationSec: Long): String {
    val totalMinutes = durationSec.coerceAtLeast(0L) / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}"
}
