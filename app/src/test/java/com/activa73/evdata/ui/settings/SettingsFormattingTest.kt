package com.activa73.evdata.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsFormattingTest {

    @Test
    fun `formate un delai de reprise en duree lisible`() {
        assertNull(formatObdRetryDelay(null))
        assertNull(formatObdRetryDelay(0L))
        assertNull(formatObdRetryDelay(-500L))
        assertEquals("1 s", formatObdRetryDelay(1L))
        assertEquals("1 s", formatObdRetryDelay(400L))
        assertEquals("45 s", formatObdRetryDelay(45_000L))
        assertEquals("1 min", formatObdRetryDelay(60_000L))
        assertEquals("1 min 1 s", formatObdRetryDelay(60_001L))
        assertEquals("1 min 30 s", formatObdRetryDelay(90_000L))
        assertEquals("1 min 59 s", formatObdRetryDelay(119_000L))
        assertEquals("2 min", formatObdRetryDelay(119_500L))
    }
}
