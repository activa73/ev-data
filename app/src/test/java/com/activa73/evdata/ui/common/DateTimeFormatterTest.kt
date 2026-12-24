package com.activa73.evdata.ui.common

import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class DateTimeFormatterTest {

    @Test
    fun `formats first day of month in french`() {
        val instant = Instant.parse("2025-12-01T10:35:00Z")

        val text = formatFrenchDateTime(
            instant = instant,
            zoneId = ZoneId.of("UTC"),
            locale = Locale.FRENCH,
        )

        assertEquals("lundi 1er décembre 2025 10h35", text)
    }

    @Test
    fun `formats regular day with leading zero minutes`() {
        val instant = Instant.parse("2025-12-02T09:05:00Z")

        val text = formatFrenchDateTime(
            instant = instant,
            zoneId = ZoneId.of("UTC"),
            locale = Locale.FRENCH,
        )

        assertEquals("mardi 2 décembre 2025 9h05", text)
    }

    @Test
    fun `formats compact date time as day month year hour minute`() {
        val instant = Instant.parse("2026-12-23T09:05:00Z")

        val text = formatShortDateTime(
            instant = instant,
            zoneId = ZoneId.of("UTC"),
            locale = Locale.FRENCH,
        )

        assertEquals("23/12/26 09:05", text)
    }
}
