package com.activa73.evdata.data.telemetry.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdPidRegistryTest {

    private fun decode(ecu: ObdEcu, did: Int, vararg bytes: Int): Double {
        val result = ObdPidRegistry.decode(ecu, did, bytes.toList())
        assertTrue("DID $ecu ${ObdDiagnosticFormatter.hex4(did)} rejeté: $result", result is ObdDecodeResult.Decoded)
        return (result as ObdDecodeResult.Decoded).value
    }

    @Test
    fun `registre trace et coherent`() {
        assertTrue(ObdPidRegistry.pids.isNotEmpty())
        assertEquals(
            ObdPidRegistry.pids.size,
            ObdPidRegistry.pids.map { it.key }.distinct().size,
        )
        for (pid in ObdPidRegistry.pids) {
            assertFalse(
                "DID bloqué dans le registre: ${pid.key}",
                ObdPrivacyPolicy.isBlocked(pid.did),
            )
            assertTrue(
                "Statut interdit dans le registre: ${pid.key}",
                pid.status == ObdPidStatus.CONFIRME || pid.status == ObdPidStatus.PROBABLE,
            )
            assertTrue(pid.confidence in 1..5)
            assertTrue(pid.expectedLengthBytes > 0)
            assertTrue(pid.labelFr.isNotBlank())
            assertTrue(pid.upstreamRef.contains(ObdPidRegistry.UPSTREAM_REPOSITORY))
            assertTrue(pid.upstreamRef.contains(ObdPidRegistry.UPSTREAM_COMMIT))
            assertTrue(pid.upstreamRef.contains("data/pids-29bit.csv"))
            assertTrue(pid.pollGroups.isNotEmpty())
        }
        assertEquals(ObdEcu.DA, ObdPidRegistry.pids.first().ecu)
        assertEquals(0x012C, ObdPidRegistry.pids.first().did)
    }

    @Test
    fun `statuts probable limites aux dids non mesures ou source seule`() {
        val probables = ObdPidRegistry.pids
            .filter { it.status == ObdPidStatus.PROBABLE }
            .map { it.key }
            .toSet()
        assertEquals(
            setOf(
                ObdDid(ObdEcu.DA, 0x3087),
                ObdDid(ObdEcu.DB, 0x91CF),
                ObdDid(ObdEcu.DB, 0x9003),
            ),
            probables,
        )
        for (pid in ObdPidRegistry.pids.filter { it.status == ObdPidStatus.PROBABLE }) {
            assertEquals(setOf(ObdPollGroup.DIAG_ONLY), pid.pollGroups)
        }
    }

    @Test
    fun `decodage des mesures cles`() {
        assertEquals(3.0, decode(ObdEcu.DA, 0x012C, 0x03), 1e-9)
        assertEquals(123.45, decode(ObdEcu.DA, 0x01F0, 0x30, 0x39), 1e-9)
        assertEquals(80.0, decode(ObdEcu.DB, 0x9002, 0x1F, 0x40), 1e-9)
        assertEquals(77.0, decode(ObdEcu.DB, 0x9001, 0x1F, 0x40), 1e-9)
        assertEquals(370.0, decode(ObdEcu.DB, 0x9005, 0x0E, 0x74), 1e-9)
        assertEquals(100.0, decode(ObdEcu.DB, 0x9284, 0xFF, 0xFE, 0x79, 0x60), 1e-9)
        assertEquals(-50.0, decode(ObdEcu.DB, 0x9284, 0x00, 0x00, 0xC3, 0x50), 1e-9)
        assertEquals(4.0, decode(ObdEcu.DB, 0x9007, 0x10, 0x00), 1e-9)
        assertEquals(2.0, decode(ObdEcu.DB, 0x9009, 0x08, 0x00), 1e-9)
        assertEquals(1.0, decode(ObdEcu.DB, 0x9012, 0x02, 0x90), 1e-9)
        assertEquals(-1.0, decode(ObdEcu.DB, 0x9013, 0x02, 0x70), 1e-9)
        assertEquals(0.0, decode(ObdEcu.DB, 0x9014, 0x02, 0x80), 1e-9)
        assertEquals(13.5, decode(ObdEcu.DB, 0x9011, 0x36, 0x00), 1e-9)
        assertEquals(110.0, decode(ObdEcu.DB, 0x9018, 0x2A, 0xF8), 1e-9)
        assertEquals(52.0, decode(ObdEcu.DB, 0x91C8, 0x00, 0xCB, 0x20), 1e-9)
        assertEquals(1.0, decode(ObdEcu.DB, 0x91CD, 0x02, 0x90), 1e-9)
        assertEquals(12345.6, decode(ObdEcu.DB, 0x925F, 0x00, 0x12, 0xD6, 0x80), 1e-9)
        assertEquals(12345.0, decode(ObdEcu.DB, 0x91CF, 0x80, 0x06, 0x07, 0x20), 1e-9)
        assertEquals(95.0, decode(ObdEcu.DB, 0x9003, 0x25, 0x1C), 1e-9)
        assertEquals(11.0, decode(ObdEcu.DA, 0x3048, 0x00, 0x0B), 1e-9)
        assertEquals(1.0, decode(ObdEcu.DA, 0x3050, 0x01), 1e-9)
        assertEquals(2.0, decode(ObdEcu.DA, 0x305A, 0x02), 1e-9)
        assertEquals(1.0, decode(ObdEcu.DA, 0x3087, 0x01), 1e-9)
        assertEquals(1.0, decode(ObdEcu.DA, 0x3088, 0x01), 1e-9)
        assertEquals(12345.6, decode(ObdEcu.DA, 0xF4A6, 0x00, 0x01, 0xE2, 0x40), 1e-9)
        assertEquals(14.5, decode(ObdEcu.DD, 0x3004, 0x38, 0xA4), 1e-9)
        assertEquals(300.0, decode(ObdEcu.DD, 0x3013, 0x01, 0x2C), 1e-9)
        assertEquals(5.0, decode(ObdEcu.DD, 0x3022, 0x02, 0x3A), 1e-9)
        assertEquals(230.0, decode(ObdEcu.DD, 0x5000, 0x08, 0xFC), 1e-9)
        assertEquals(56.78, decode(ObdEcu.TWO_D, 0x4B04, 0x16, 0x2E), 1e-9)
    }

    @Test
    fun `decodage DA F4B3 sur octets 2 et 3 uniquement`() {
        val payload = MutableList(19) { 0 }
        payload[0] = 0xAA
        payload[1] = 0x00
        payload[2] = 0x2A
        payload[3] = 0xBB
        val result = ObdPidRegistry.decode(ObdEcu.DA, 0xF4B3, payload)
        assertEquals(2.1, (result as ObdDecodeResult.Decoded).value, 1e-9)
    }

    @Test
    fun `garde-fous presents sur les dids pieges`() {
        val da3048 = ObdPidRegistry.find(ObdEcu.DA, 0x3048)
        assertNotNull(da3048)
        assertTrue(da3048!!.mappingGuard!!.contains("jamais"))
        assertEquals(setOf(ObdPollGroup.DIAG_ONLY), da3048.pollGroups)

        val db91cf = ObdPidRegistry.find(ObdEcu.DB, 0x91CF)!!
        assertTrue(db91cf.mappingGuard!!.contains("odomètre"))
        assertEquals(ObdPidStatus.PROBABLE, db91cf.status)
        assertEquals(setOf(ObdPollGroup.DIAG_ONLY), db91cf.pollGroups)

        val db9003 = ObdPidRegistry.find(ObdEcu.DB, 0x9003)!!
        assertTrue(db9003.mappingGuard!!.contains("SoH"))
        assertEquals(ObdPidStatus.PROBABLE, db9003.status)
        assertEquals(setOf(ObdPollGroup.DIAG_ONLY), db9003.pollGroups)

        val dd3022 = ObdPidRegistry.find(ObdEcu.DD, 0x3022)!!
        assertTrue(dd3022.mappingGuard!!.contains("-52"))
        assertEquals(0.0, decode(ObdEcu.DD, 0x3022, 0x02, 0x08), 1e-9)

        val brake = ObdPidRegistry.find(ObdEcu.TWO_D, 0x4B04)!!
        assertTrue(brake.mappingGuard!!.contains("charge"))
        assertFalse(brake.pollGroups.contains(ObdPollGroup.CHARGE))
    }

    @Test
    fun `rejet did inconnu et charge utile tronquee`() {
        val unknown = ObdPidRegistry.decode(ObdEcu.DA, 0x1234, listOf(0x01))
        assertTrue(unknown is ObdDecodeResult.Rejected)
        assertEquals(ObdRejectReason.UNKNOWN_DID, (unknown as ObdDecodeResult.Rejected).reason)

        val truncated = ObdPidRegistry.decode(ObdEcu.DB, 0x9002, listOf(0x1F))
        assertTrue(truncated is ObdDecodeResult.Rejected)
        assertEquals(ObdRejectReason.TRUNCATED, (truncated as ObdDecodeResult.Rejected).reason)
    }
}
