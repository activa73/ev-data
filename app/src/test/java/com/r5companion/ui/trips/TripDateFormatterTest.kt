package com.r5companion.ui.trips

import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class TripDateFormatterTest {

    @Test
    fun `formats first day of month in french`() {
        val instant = Instant.parse("2025-12-01T10:35:00Z")

        val text = formatTripStartDateTime(
            instant = instant,
            zoneId = ZoneId.of("UTC"),
            locale = Locale.FRENCH,
        )

        assertEquals("lundi 1er décembre 10h35", text)
    }

    @Test
    fun `formats regular day with leading zero minutes`() {
        val instant = Instant.parse("2025-12-02T09:05:00Z")

        val text = formatTripStartDateTime(
            instant = instant,
            zoneId = ZoneId.of("UTC"),
            locale = Locale.FRENCH,
        )

        assertEquals("mardi 2 décembre 9h05", text)
    }
}
