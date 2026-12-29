package com.activa73.evdata.data.telemetry.obd.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCapturePinTest {

    @Test
    fun `verification pin rejette les formats invalides`() {
        assertFalse(ObdCapturePin.verify(""))
        assertFalse(ObdCapturePin.verify("123"))
        assertFalse(ObdCapturePin.verify("12345"))
        assertFalse(ObdCapturePin.verify("12a4"))
        assertFalse(ObdCapturePin.verify("0000"))
    }

    @Test
    fun `hash sale compare sans stocker le code en clair`() {
        val hash = "f7782ad298d69ea2ad8185f0c86c0e643754d802618c50d3ca2af9ec17d1a769"
        assertTrue(PinHasher.matches("1234", "test-salt", hash))
        assertTrue(PinHasher.matches("1234", "test-salt", hash.uppercase()))
        assertFalse(PinHasher.matches("1235", "test-salt", hash))
        assertFalse(PinHasher.matches("1234", "autre-sel", hash))
        assertFalse(PinHasher.matches("1234", "test-salt", "pas-un-hex"))
    }

    @Test
    fun `acces verrouille par defaut et refuse un mauvais code`() {
        val access = ObdCaptureAccess()
        assertFalse(access.unlocked.value)
        assertFalse(access.unlock("0000"))
        assertFalse(access.unlocked.value)
        access.lock()
        assertFalse(access.unlocked.value)
    }
}
