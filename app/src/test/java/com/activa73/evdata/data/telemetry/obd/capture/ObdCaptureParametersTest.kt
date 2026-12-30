package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCaptureParametersTest {

    private val header =
        "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr," +
            "decoding_en,decoding_fr,example,notes_en,notes_fr"

    @Test
    fun `parse csv 29 bits avec bome guillemets filtrage et doublons`() {
        val csv = "\uFEFF$header\r\n" +
            "DB,18DADBF1,9001,2,identified,5,measured,\"Battery SOC\",\"Charge réelle, pack\",raw x 0,01,,,,\r\n" +
            "DA,18DADAF1,F802,17,identified,5,measured,VIN,VIN,,,,,\r\n" +
            "ZZ,18DAZZF1,0001,1,unknown,,,X,X,,,,,\r\n" +
            "DB,18DADBF1,9001,2,identified,5,measured,\"Battery SOC\",\"Doublon\",raw x 0,01,,,,\r\n" +
            "DF,18DADFF1,012C,4,probable,3,source,Only English,,raw,,,,\r\n" +
            "DA,18DADBF1,0002,2,identified,4,source,Mauvaise requete,Mauvaise requete,,,,,\r\n" +
            "DA,18DADAF1,XYZ,2,identified,4,source,Invalide,Invalide,,,,,\r\n" +
            "DA,18DADAF1,0003,2,identified,4,source,\"Tension, pack\",\"Quote \"\"test\"\"\",,,,,,\r\n"

        val result = ObdCaptureParametersCsv.parse(csv)

        assertNull(result.error)
        assertEquals(3, result.imported)
        assertEquals(1, result.filtered)
        assertEquals(4, result.ignored)
        assertEquals(
            listOf("DB-9001", "DF-012C", "DA-0003"),
            result.parameters.map { it.key },
        )
        val db = result.parameters[0]
        assertEquals("Charge réelle, pack", db.name)
        assertEquals(0x9001, db.did)
        assertEquals(2, db.lengthBytes)
        assertEquals(5, db.confidence)
        assertEquals("identified", db.status)
        assertEquals("18DADBF1", db.requestId)
        assertEquals("Only English", result.parameters[1].name)
        assertEquals("Quote \"test\"", result.parameters[2].name)
        assertTrue(result.message.contains("3 paramètre(s) importé(s)"))
        assertTrue(result.message.contains("1 filtré(s)"))
        assertTrue(result.message.contains("4 ignoré(s)"))
        assertFalse(result.preselectAll)
    }

    @Test
    fun `export liste selection puis reimport restaure les parametres coches`() {
        val source = "\uFEFF$header\r\n" +
            "DB,18DADBF1,9001,2,identified,5,measured,\"Battery SOC\",\"Charge réelle, pack\",raw x 0,01,,,,\r\n" +
            "DA,18DADAF1,0003,2,identified,4,source,\"Tension, pack\",\"Quote \"\"test\"\"\",,,,,,\r\n" +
            "DA,18DADAF1,012C,1,identified,5,measured,Wake,Wake,,,,,\r\n"
        val parsed = ObdCaptureParametersCsv.parse(source)
        val selected = listOf(parsed.parameters[0], parsed.parameters[1])

        val exported = ObdCaptureCsv.buildParameterSelection(selected)

        assertTrue(exported.startsWith("\uFEFF${ObdCaptureCsv.PARAMETERS_HEADER}\n"))
        assertTrue(exported.contains("DB,18DADBF1,9001,2,identified,5,,,\"Charge réelle, pack\""))
        assertTrue(exported.contains(OBD_LIST_SELECTION_MARKER))
        val reimported = ObdCaptureParametersCsv.parse(exported)
        assertTrue(reimported.preselectAll)
        assertEquals(listOf("DB-9001", "DA-0003"), reimported.parameters.map { it.key })
        assertEquals(
            listOf("Charge réelle, pack", "Quote \"test\""),
            reimported.parameters.map { it.name },
        )
        assertEquals(2, reimported.parameters[0].lengthBytes)
        assertEquals("identified", reimported.parameters[0].status)
        assertEquals(5, reimported.parameters[0].confidence)
    }

    @Test
    fun `entete csv invalide ou vide retourne une erreur`() {
        assertTrue(ObdCaptureParametersCsv.parse("").error != null)
        assertTrue(
            ObdCaptureParametersCsv.parse("foo,bar\n1,2\n").error
                ?.contains("ecu/did") == true,
        )
    }

    @Test
    fun `parse csp car scanner avec filtrage confidentialite et doublons`() {
        val csp = "\uFEFF[" +
            "{\"CMD\":\"2201A1\",\"HDR\":\"DADAF1\",\"NM\":\"BAT Tension [DA 01A1]\",\"SNM\":\"01A1\"}," +
            "{\"CMD\":\"229001\",\"HDR\":\"DADBF1\",\"NM\":\"BAT Charge réelle [DB 9001]\",\"SNM\":\"Charge\"}," +
            "{\"CMD\":\"22F802\",\"HDR\":\"DADAF1\",\"NM\":\"VIN\",\"SNM\":\"VIN\"}," +
            "{\"CMD\":\"220100\",\"HDR\":\"DA2DF1\",\"NM\":\"Angle du volant [2D 0100]\",\"SNM\":\"0100\"}," +
            "{\"CMD\":\"229001\",\"HDR\":\"DADBF1\",\"NM\":\"Doublon\",\"SNM\":\"9001\"}," +
            "{\"CMD\":\"2E0001\",\"HDR\":\"DADAF1\",\"NM\":\"Ecriture\",\"SNM\":\"0001\"}," +
            "{\"CMD\":\"220002\",\"HDR\":\"DA11F1\",\"NM\":\"ECU inconnu\",\"SNM\":\"0002\"}," +
            "{\"CMD\":\"220003\",\"HDR\":\"DAD4F1\",\"NM\":\"\",\"SNM\":\"Nom court\"}" +
            "]"

        val result = ObdCaptureParameterImport.parse("r5-full-fr.CSP", csp)

        assertNull(result.error)
        assertEquals(4, result.imported)
        assertEquals(1, result.filtered)
        assertEquals(3, result.ignored)
        assertEquals(
            listOf("DA-01A1", "DB-9001", "2D-0100", "D4-0003"),
            result.parameters.map { it.key },
        )
        val da = result.parameters[0]
        assertEquals("BAT Tension", da.name)
        assertEquals(0x01A1, da.did)
        assertEquals("csp", da.status)
        assertEquals("18DADAF1", da.requestId)
        assertEquals("Nom court", result.parameters[3].name)
        assertEquals("Angle du volant", result.parameters[2].name)
        assertFalse(result.parameters.any { it.did == 0xF802 })
        assertFalse(result.parameters.any { it.name.contains("[DA ") })
    }

    @Test
    fun `detection par extension csv csp et extension refusee`() {
        val csv = "$header\nDB,18DADBF1,9001,2,identified,5,measured,BSOC,Charge réelle\n"
        val csp = "[{\"CMD\":\"2201A1\",\"HDR\":\"DADAF1\",\"NM\":\"Tension\",\"SNM\":\"01A1\"}]"

        val csvResult = ObdCaptureParameterImport.parse("pids-29bit.csv", csv)
        assertNull(csvResult.error)
        assertEquals(1, csvResult.imported)

        val cspResult = ObdCaptureParameterImport.parse("releve.csp", csp)
        assertNull(cspResult.error)
        assertEquals(1, cspResult.imported)

        val unknown = ObdCaptureParameterImport.parse("notes.txt", csv)
        assertTrue(unknown.error?.contains(".csv ou .csp") == true)
        assertEquals(0, unknown.imported)

        val invalidCsp = ObdCaptureParameterImport.parse("bad.csp", "pas du json")
        assertTrue(invalidCsp.error?.contains("CSP invalide") == true)
    }

    @Test
    fun `valeur brute est un entier non signe gros boutiste`() {
        assertEquals(
            "3000",
            ObdCaptureFormatting.rawValue(ObdUdsResponse.Data(0x9001, listOf(0x0B, 0xB8))),
        )
        assertEquals(
            "255",
            ObdCaptureFormatting.rawValue(ObdUdsResponse.Data(0x0001, listOf(0xFF))),
        )
        assertEquals(
            "18446744073709551615",
            ObdCaptureFormatting.rawValue(
                ObdUdsResponse.Data(0x0001, List(8) { 0xFF }),
            ),
        )
        assertEquals("", ObdCaptureFormatting.rawValue(ObdUdsResponse.Data(0x0001, emptyList())))
        assertEquals("", ObdCaptureFormatting.rawValue(ObdUdsResponse.Data(0x0001, List(9) { 0x01 })))
        assertEquals("", ObdCaptureFormatting.rawValue(ObdUdsResponse.NoData))
        assertEquals(
            "",
            ObdCaptureFormatting.rawValue(ObdUdsResponse.NegativeResponse(0x22, 0x31)),
        )
    }
}
