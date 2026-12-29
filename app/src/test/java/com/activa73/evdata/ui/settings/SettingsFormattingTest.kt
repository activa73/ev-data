package com.activa73.evdata.ui.settings

import com.activa73.evdata.data.telemetry.obd.ObdConnectionIssue
import com.activa73.evdata.data.telemetry.obd.ObdConnectionStatus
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

    @Test
    fun `formate les etats et motifs de connexion obd`() {
        assertEquals("Déconnecté", formatObdConnectionStatus(ObdConnectionStatus.DISCONNECTED))
        assertEquals("Connexion en cours", formatObdConnectionStatus(ObdConnectionStatus.CONNECTING))
        assertEquals("Connecté", formatObdConnectionStatus(ObdConnectionStatus.CONNECTED))
        assertEquals(
            "Occupé par un autre appareil",
            formatObdConnectionStatus(ObdConnectionStatus.OCCUPIED),
        )
        assertEquals("Indisponible", formatObdConnectionStatus(ObdConnectionStatus.UNAVAILABLE))

        assertNull(formatObdConnectionIssue(ObdConnectionIssue.NONE))
        assertEquals(
            "Dongle OBD introuvable",
            formatObdConnectionIssue(ObdConnectionIssue.DEVICE_NOT_FOUND),
        )
        assertEquals(
            "Dongle OBD occupé par un autre appareil",
            formatObdConnectionIssue(ObdConnectionIssue.OCCUPIED),
        )
        assertEquals(
            "Circuit OBD ouvert après plusieurs échecs",
            formatObdConnectionIssue(ObdConnectionIssue.CIRCUIT_OPEN),
        )
        assertEquals(
            "Capture OBD en cours",
            formatObdConnectionIssue(ObdConnectionIssue.CAPTURE_ACTIVE),
        )
    }
}
