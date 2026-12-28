package com.activa73.evdata.data.telemetry.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdPrivacyPolicyTest {

    @Test
    fun `identifiants prives upstream et historique des charges bloques`() {
        val upstreamPrivateIds = listOf(
            0xF190, 0xF802, 0xF18C, 0xF010, 0xFE08, 0xFE0A,
            0x901B, 0x901C, 0x901D, 0x925E, 0x9282, 0x4B3A,
            0xFD00, 0xFD01, 0xFD02, 0xFD03, 0xFD04,
            0x0112, 0xF1F0, 0x0901, 0xF1F3,
            0x1215, 0x1220, 0x1230, 0x1235, 0x1240,
            0xFD10, 0xFD11, 0xFD12, 0xFD13, 0xFD14, 0xFD15, 0xFD16, 0xFD20,
            0x91D1, 0x91D2, 0x91FF, 0x4BA0, 0x4BA1, 0x4BA2, 0x4BA3,
            0x5070, 0x5071, 0x5072, 0x5073, 0x5074, 0x5075,
        )
        for (did in upstreamPrivateIds) {
            assertTrue(
                "DID upstream privé non bloqué: ${ObdDiagnosticFormatter.hex4(did)}",
                ObdPrivacyPolicy.isBlocked(did),
            )
        }
        for (did in 0x926E..0x9278) {
            assertTrue("historique usage non bloqué: ${ObdDiagnosticFormatter.hex4(did)}", ObdPrivacyPolicy.isBlocked(did))
        }
        val chargeHistory = listOf(
            0x01C5, 0x01C7, 0x01CE, 0x01D0, 0x01D3, 0x01D5, 0x01D7, 0x01DB,
            0x3063, 0x3064, 0x3065, 0x3068, 0x3069, 0x306A, 0x306B, 0x306C,
            0x306D, 0x306E, 0x3070, 0x308D, 0x30C4,
            0x5003, 0x5005, 0x5006, 0x5007, 0x5008, 0x5009,
        )
        for (did in chargeHistory) {
            assertTrue(
                "historique de charge non bloqué: ${ObdDiagnosticFormatter.hex4(did)}",
                ObdPrivacyPolicy.isBlocked(did),
            )
        }
        assertFalse(ObdPrivacyPolicy.isBlocked(0x9005))
        assertFalse(ObdPrivacyPolicy.isBlocked(0xF4B3))
    }

    @Test
    fun `aucun did bloque dans le registre et rejet au decodage`() {
        assertTrue(
            ObdPidRegistry.pids.none { pid ->
                ObdPrivacyPolicy.isBlocked(pid.did)
            },
        )

        for (did in listOf(0xF802, 0x01C5, 0x5009, 0x9278)) {
            val result = ObdPidRegistry.decode(ObdEcu.DA, did, listOf(1, 2, 3, 4))
            assertTrue(result is ObdDecodeResult.Rejected)
            result as ObdDecodeResult.Rejected
            assertEquals(ObdRejectReason.EXCLUDED_DID, result.reason)
        }
    }

    @Test
    fun `diagnostic caviarde les dids bloques`() {
        val vinPayload = "VIN_TEST".map { it.code }.toList()
        val raw = ObdDiagnosticFormatter.formatRawResponse(
            ObdEcu.DA,
            ObdUdsResponse.Data(0xF802, vinPayload),
        )
        assertTrue(raw.contains("bloqué"))
        assertFalse(raw.contains("56 46 31"))
        assertFalse(raw.contains("VF1"))

        val rejected = ObdDiagnosticFormatter.formatDecoded(
            ObdDecodeResult.Rejected(
                ObdEcu.DA,
                0x01C5,
                ObdRejectReason.EXCLUDED_DID,
                "DID bloqué",
            ),
        )
        assertTrue(rejected.contains("bloqué"))
        assertTrue(rejected.contains("01C5"))

        val allowedData = ObdDiagnosticFormatter.formatRawResponse(
            ObdEcu.DB,
            ObdUdsResponse.Data(0x9005, listOf(0x0E, 0x74)),
        )
        assertTrue(allowedData.contains("DB 9005"))
        assertTrue(allowedData.contains("0E 74"))

        val pid = ObdPidRegistry.find(ObdEcu.DB, 0x9005)!!
        val decoded = ObdDiagnosticFormatter.formatDecoded(
            ObdDecodeResult.Decoded(pid, 370.0),
        )
        assertTrue(decoded.contains("DB 9005"))
        assertTrue(decoded.contains("370.0"))
        assertTrue(decoded.contains("V"))

        assertEquals(
            "DA: NO DATA",
            ObdDiagnosticFormatter.formatRawResponse(ObdEcu.DA, ObdUdsResponse.NoData),
        )
        assertEquals(
            "DB: 7F 22 31",
            ObdDiagnosticFormatter.formatRawResponse(
                ObdEcu.DB,
                ObdUdsResponse.NegativeResponse(0x22, 0x31),
            ),
        )
    }
}
