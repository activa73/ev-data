package com.activa73.evdata.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatterTest {

    @Test
    fun `formats duration as hours and minutes`() {
        assertEquals("00:00", formatDurationHhMm(0L))
        assertEquals("00:01", formatDurationHhMm(90L))
        assertEquals("01:00", formatDurationHhMm(3_600L))
        assertEquals("01:01", formatDurationHhMm(3_661L))
        assertEquals("25:00", formatDurationHhMm(90_000L))
    }

    @Test
    fun `clamps negative duration to zero`() {
        assertEquals("00:00", formatDurationHhMm(-10L))
    }
}
