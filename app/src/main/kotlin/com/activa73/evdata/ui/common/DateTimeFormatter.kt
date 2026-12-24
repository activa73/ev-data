package com.activa73.evdata.ui.common

import kotlinx.datetime.Instant
import java.time.Instant as JavaInstant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Formate le début d'un trajet en français, ex. « lundi 1er décembre 2026 10h35 ». */
fun formatFrenchDateTime(
    instant: Instant,
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.FRENCH,
): String {
    val dateTime = JavaInstant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(zoneId)
    val dayOfWeek = dateTime.dayOfWeek.getDisplayName(TextStyle.FULL, locale).lowercase(locale)
    val month = dateTime.month.getDisplayName(TextStyle.FULL, locale).lowercase(locale)
    val day = if (dateTime.dayOfMonth == 1) "1er" else dateTime.dayOfMonth.toString()
    val minute = dateTime.minute.toString().padStart(2, '0')
    return "$dayOfWeek $day $month ${dateTime.year} ${dateTime.hour}h$minute"
}

/** Format compact pour les horodatages : « 23/12/26 10:47 ». */
fun formatShortDateTime(
    instant: Instant,
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.FRENCH,
): String {
    val formatter = DateTimeFormatter.ofPattern("dd/MM/yy HH:mm", locale)
    return JavaInstant.ofEpochMilli(instant.toEpochMilliseconds())
        .atZone(zoneId)
        .format(formatter)
}
