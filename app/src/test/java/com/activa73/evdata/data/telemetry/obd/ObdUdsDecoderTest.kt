package com.activa73.evdata.data.telemetry.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdUdsDecoderTest {

    @Test
    fun `reponse simple avec echo et sorties ELM327`() {
        val response = ObdUdsDecoder.decode(
            ">22 9002\r62 90 02 1F 40\r>",
            expectedDid = 0x9002,
        )
        assertEquals(ObdUdsResponse.Data(0x9002, listOf(0x1F, 0x40)), response)
    }

    @Test
    fun `reponse simple avec numero de ligne et sans en-tete`() {
        val response = ObdUdsDecoder.decode("0: 62 90 02 1F 40")
        assertEquals(ObdUdsResponse.Data(0x9002, listOf(0x1F, 0x40)), response)
    }

    @Test
    fun `reponse ISO-TP simple avec en-tetes 11 et 29 bits`() {
        assertEquals(
            ObdUdsResponse.Data(0x9002, listOf(0x1F, 0x40)),
            ObdUdsDecoder.decode("7E8 05 62 90 02 1F 40"),
        )
        assertEquals(
            ObdUdsResponse.Data(0x9002, listOf(0x1F, 0x40)),
            ObdUdsDecoder.decode("18DAF1DB 05 62 90 02 1F 40"),
        )
    }

    @Test
    fun `multi-trames avec en-tete et bourrage`() {
        val text = """
            18DAF1DA 10 16 62 F4 B3 01 02 03
            18DAF1DA 21 04 05 06 07 08 09 0A
            18DAF1DA 22 0B 0C 0D 0E 0F 10 11
            18DAF1DA 23 12 13 00 00 00 00 00
        """.trimIndent()
        val response = ObdUdsDecoder.decode(text, expectedDid = 0xF4B3)
        assertTrue(response is ObdUdsResponse.Data)
        response as ObdUdsResponse.Data
        assertEquals(0xF4B3, response.did)
        assertEquals(19, response.payload.size)
        assertEquals((1..19).toList(), response.payload)
    }

    @Test
    fun `multi-trames sans en-tete avec numero de ligne et bandeau ELM`() {
        val text = """
            014
            0: 10 16 62 F4 B3 01 02 03
            1: 21 04 05 06 07 08 09 0A
            2: 22 0B 0C 0D 0E 0F 10 11
            3: 23 12 13
        """.trimIndent()
        val response = ObdUdsDecoder.decode(text) as ObdUdsResponse.Data
        assertEquals(0xF4B3, response.did)
        assertEquals((1..19).toList(), response.payload)
    }

    @Test
    fun `multi-trames ELM avec en-tete CAN et numeros de ligne hexadecimaux`() {
        val text = """
            07B 0: 62 01 C6 11 22
            07B 1: 33 44
            07B 9: 55 66
            07B A: 77 88
            07B F: 99 AA
        """.trimIndent()
        val response = ObdUdsDecoder.decode(text, expectedDid = 0x01C6)
        assertTrue(response is ObdUdsResponse.Data)
        response as ObdUdsResponse.Data
        assertEquals(0x01C6, response.did)
        assertEquals(listOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88, 0x99, 0xAA), response.payload)
    }

    @Test
    fun `trame de flux ignoree pendant la reassemblage`() {
        val text = """
            18DAF1DA 10 09 62 90 02 01 02 03
            18DAF1DA 30 00 00 00 00 00 00 00
            18DAF1DA 21 04 05 06
        """.trimIndent()
        val response = ObdUdsDecoder.decode(text) as ObdUdsResponse.Data
        assertEquals(0x9002, response.did)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), response.payload)
    }

    @Test
    fun `no data et searching renvoient no data`() {
        assertEquals(
            ObdUdsResponse.NoData,
            ObdUdsDecoder.decode("SEARCHING...\rNO DATA\r>"),
        )
        assertEquals(ObdUdsResponse.NoData, ObdUdsDecoder.decode(">SEARCHING..."))
        assertEquals(ObdUdsResponse.NoData, ObdUdsDecoder.decode("   "))
    }

    @Test
    fun `erreurs adaptateur et CAN remontees`() {
        assertEquals(ObdUdsResponse.Error("ERROR"), ObdUdsDecoder.decode("ERROR"))
        assertEquals(
            ObdUdsResponse.Error("CAN ERROR"),
            ObdUdsDecoder.decode("CAN ERROR"),
        )
        assertEquals(
            ObdUdsResponse.Error("UNABLE TO CONNECT"),
            ObdUdsDecoder.decode("UNABLE TO CONNECT"),
        )
        assertEquals(ObdUdsResponse.Error("?"), ObdUdsDecoder.decode("?"))
    }

    @Test
    fun `reponse negative UDS`() {
        assertEquals(
            ObdUdsResponse.NegativeResponse(service = 0x22, nrc = 0x31),
            ObdUdsDecoder.decode("7F 22 31"),
        )
        assertEquals(
            ObdUdsResponse.NegativeResponse(service = 0x22, nrc = 0x31),
            ObdUdsDecoder.decode("7E8 03 7F 22 31"),
        )
    }

    @Test
    fun `reponses malformees rejetees`() {
        assertTrue(ObdUdsDecoder.decode("62 90") is ObdUdsResponse.Malformed)
        assertTrue(ObdUdsDecoder.decode("63 90 02 00") is ObdUdsResponse.Malformed)
        assertTrue(ObdUdsDecoder.decode("GG 90 02") is ObdUdsResponse.Malformed)
        assertTrue(ObdUdsDecoder.decode("05 62 90 02") is ObdUdsResponse.Malformed)

        val wrongDid = ObdUdsDecoder.decode(
            "62 90 05 1F 40",
            expectedDid = 0x9002,
        )
        assertTrue(wrongDid is ObdUdsResponse.Malformed)
        assertTrue((wrongDid as ObdUdsResponse.Malformed).reason.contains("9002"))
    }

    @Test
    fun `multitrame tronquee rejetee`() {
        val text = """
            18DAF1DA 10 09 62 90 02 01 02 03
            18DAF1DA 21 04 05
        """.trimIndent()
        val response = ObdUdsDecoder.decode(text)
        assertTrue(response is ObdUdsResponse.Malformed)
        assertTrue((response as ObdUdsResponse.Malformed).reason.contains("tronqu"))
    }
}
