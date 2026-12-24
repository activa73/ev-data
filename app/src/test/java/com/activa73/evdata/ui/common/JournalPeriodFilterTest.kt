package com.activa73.evdata.ui.common

import com.activa73.evdata.domain.usecase.Period
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class JournalPeriodFilterTest {

    @Test
    fun `week bounds follow monday in local timezone`() {
        val zone = ZoneId.of("Europe/Paris")
        val now = Instant.parse("2026-12-23T11:00:00Z")

        val bounds = periodBounds(Period.SEMAINE, now, zone)

        assertEquals(Instant.parse("2026-12-20T23:00:00Z").toEpochMilliseconds(), bounds.startMs)
        assertEquals(Instant.parse("2026-12-27T23:00:00Z").toEpochMilliseconds(), bounds.endMs)
        assertTrue(Instant.parse("2026-12-21T09:00:00Z").isWithin(bounds))
        assertTrue(!Instant.parse("2026-12-20T09:00:00Z").isWithin(bounds))
    }

    @Test
    fun `total period has no bounds`() {
        val bounds = periodBounds(
            Period.TOUT,
            Instant.parse("2026-12-23T11:00:00Z"),
            ZoneId.of("UTC"),
        )

        assertNull(bounds.startMs)
        assertNull(bounds.endMs)
    }
}
