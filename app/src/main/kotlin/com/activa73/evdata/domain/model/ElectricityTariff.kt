package com.activa73.evdata.domain.model

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable
import java.time.ZoneId
import java.util.Locale

@Serializable
enum class ElectricityTariffType(val label: String) {
    STANDARD("Standard"),
    HP_HC("Heures pleines / Heures creuses"),
}

@Serializable
data class HcTimeRange(
    val startMinute: Int,
    val endMinute: Int,
) {
    fun contains(minuteOfDay: Int): Boolean {
        val minute = minuteOfDay.mod(MINUTES_PER_DAY)
        val start = startMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        val end = endMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        if (start == end) return false
        return if (start < end) {
            minute in start until end
        } else {
            minute >= start || minute < end
        }
    }

    fun format(): String = "${formatTime(startMinute)} → ${formatTime(endMinute)}"

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        val DEFAULT_NIGHT = HcTimeRange(startMinute = 22 * 60, endMinute = 6 * 60)
        val DEFAULT_MIDDAY = HcTimeRange(startMinute = 12 * 60, endMinute = 14 * 60)

        fun parseTime(value: String): Int? {
            val match = TIME_REGEX.matchEntire(value.trim()) ?: return null
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return hour * 60 + minute
        }

        fun formatTime(minuteOfDay: Int): String {
            val clamped = minuteOfDay.mod(MINUTES_PER_DAY)
            return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
        }

        private val TIME_REGEX = Regex("^(\\d{1,2}):(\\d{2})$")
    }
}

fun UserSettings.electricityTariffAtMinute(minuteOfDay: Int): Double = when (tariffType) {
    ElectricityTariffType.STANDARD -> tariffStandardEurPerKwh
    ElectricityTariffType.HP_HC -> {
        val offPeak = hcRanges.any { range -> range.contains(minuteOfDay) }
        if (offPeak) tariffHcEurPerKwh else tariffHpEurPerKwh
    }
}

fun UserSettings.electricityTariffAt(
    instant: Instant,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Double {
    val local = java.time.Instant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(zoneId)
    return electricityTariffAtMinute(local.hour * 60 + local.minute)
}
