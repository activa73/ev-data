package com.activa73.evdata.data.telemetry.obd.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ObdCaptureCsvTest {

    private val utc = ZoneId.of("UTC")
    private val timestamp = Instant.parse("2026-12-29T13:14:15Z").toEpochMilli()

    @Test
    fun `nom de fichier horodate au format attendu`() {
        assertEquals(
            "20261229-131415.csv",
            ObdCaptureCsv.fileName(timestamp, utc),
        )
    }

    @Test
    fun `csv contient bome en tete colonnes et une ligne par evenement`() {
        val entries = listOf(
            ObdCaptureLogEntry(
                id = 1,
                timestampMillis = timestamp,
                event = ObdCaptureEvent.CONNECTION,
                result = "connecte",
                message = "Dongle OBD connecté",
            ),
            ObdCaptureLogEntry(
                id = 2,
                timestampMillis = timestamp + 1_000,
                event = ObdCaptureEvent.QUERY,
                ecuAddress = 0xDA,
                ecuName = "Superviseur DA",
                did = 0x012C,
                parameterName = "Tension",
                request = "22 012C",
                result = "reponse_positive",
                durationMs = 42L,
                sentFrame = "22 012C",
                receivedFrame = "62 01 2C 03",
            ),
            ObdCaptureLogEntry(
                id = 3,
                timestampMillis = timestamp + 2_000,
                event = ObdCaptureEvent.QUERY,
                ecuAddress = 0xDB,
                ecuName = "ECU DB",
                did = 0x0001,
                request = "22 0001",
                result = "aucune_reponse",
                durationMs = 1_500L,
                sentFrame = "22 0001",
                receivedFrame = "NO DATA",
                message = "NO DATA",
            ),
            ObdCaptureLogEntry(
                id = 4,
                timestampMillis = timestamp + 3_000,
                event = ObdCaptureEvent.QUERY,
                ecuAddress = 0xDA,
                ecuName = "Superviseur DA",
                did = 0xF802,
                request = "22 F802",
                result = "reponse_positive",
                receivedFrame = "62 F8 02 56 46 31",
                message = "VIN_TEST",
            ),
            ObdCaptureLogEntry(
                id = 5,
                timestampMillis = timestamp + 4_000,
                event = ObdCaptureEvent.ERROR,
                result = "erreur",
                message = "ligne;avec \"guillemets\"",
            ),
        )

        val csv = ObdCaptureCsv.build(entries, utc)

        assertTrue(csv.startsWith("\uFEFF${ObdCaptureCsv.HEADER}\n"))
        assertFalse(csv.contains("F802"))
        assertFalse(csv.contains("VF1"))
        assertFalse(csv.contains("VIN_TEST"))
        assertFalse(csv.contains("56 46 31"))

        val rows = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(5, rows.size)
        assertEquals(12, rows[1].split(";").size)
        assertTrue(rows[1].contains("connexion"))
        assertTrue(
            rows[2].contains(";requete_uds22;Superviseur DA;DA;01 2C;Tension;;42;22 01 2C;62 01 2C 03;;03"),
        )
        assertTrue(
            rows[3].contains(";requete_uds22;ECU DB;DB;00 01;;;1500;22 00 01;NO DATA;NO DATA;"),
        )
        assertTrue(rows[4].contains("\"ligne;avec \"\"guillemets\"\"\""))
    }

    @Test
    fun `csv filtre les dids bloques et les trames sensibles`() {
        val blockedEntries = listOf(
            ObdCaptureLogEntry(
                id = 1,
                timestampMillis = timestamp,
                event = ObdCaptureEvent.QUERY,
                ecuAddress = 0xDA,
                ecuName = "Superviseur DA",
                did = 0xF190,
                request = "22 F190",
                result = "reponse_positive",
                receivedFrame = "62 F1 90 56 46 31",
                message = "VIN",
            ),
            ObdCaptureLogEntry(
                id = 2,
                timestampMillis = timestamp,
                event = ObdCaptureEvent.QUERY,
                ecuAddress = 0xDB,
                ecuName = "ECU DB",
                did = 0x012C,
                request = "22 012C",
                result = "aucune_reponse",
            ),
        )

        val csv = ObdCaptureCsv.build(blockedEntries, utc)

        assertFalse(csv.contains("F190"))
        assertFalse(csv.contains("VF1"))
        val rows = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, rows.size)
        assertTrue(rows[1].contains("ECU DB;DB;01 2C"))
    }

    @Test
    fun `nom de fichier serie continue horodate au format attendu`() {
        assertEquals(
            "20261229-131415.csv",
            ObdCaptureCsv.seriesFileName(timestamp, utc),
        )
    }

    @Test
    fun `nom de fichier liste selection horodate au format attendu`() {
        assertEquals(
            "20261229-131415_Input_liste.csv",
            ObdCaptureCsv.selectionFileName(timestamp, utc),
        )
    }

    @Test
    fun `nom de fichier liste jointe reprend la base de la capture`() {
        assertEquals(
            "20261229-131415_Input_liste.csv",
            ObdCaptureCsv.attachedSelectionFileName("20261229-131415.csv"),
        )
    }

    @Test
    fun `csv serie continue utilise le meme format que export datas`() {
        assertEquals(ObdCaptureCsv.HEADER, ObdCaptureCsv.SERIES_HEADER)
        val entries = listOf(
            ObdCaptureSeriesEntry(
                timestampMillis = timestamp,
                ecuCode = "DB",
                ecuAddress = 0xDB,
                did = 0x9001,
                parameterName = "Charge réelle, pack",
                rawFrame = "62 90 01 0B B8",
                durationMs = 37L,
                sentFrame = "22 9001",
            ),
            ObdCaptureSeriesEntry(
                timestampMillis = timestamp + 500,
                ecuCode = "DA",
                ecuAddress = 0xDA,
                did = 0xF802,
                parameterName = "VIN",
                rawFrame = "62 F8 02 7B",
            ),
            ObdCaptureSeriesEntry(
                timestampMillis = timestamp + 1_000,
                ecuCode = "DA",
                ecuAddress = 0xDA,
                did = 0x0001,
                parameterName = "Nom;avec \"guillemets\"",
                rawFrame = "NO DATA",
                durationMs = 12L,
                sentFrame = "22 0001",
                message = "NO DATA",
            ),
        )

        val csv = ObdCaptureCsv.buildSeries(entries, utc)

        assertTrue(csv.startsWith("\uFEFF${ObdCaptureCsv.SERIES_HEADER}\n"))
        assertFalse(csv.contains("F802"))
        assertFalse(csv.contains("VIN"))
        assertFalse(csv.contains("62 F8 02"))
        val rows = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, rows.size)
        assertEquals(
            "2026-12-29T13:14:15Z;lecture_continue;LBC (HEV);DB;90 01;" +
                "Charge réelle, pack;;37;22 90 01;62 90 01 0B B8;;0B B8",
            rows[1],
        )
        assertEquals(
            "2026-12-29T13:14:16Z;lecture_continue;EVC-HCM-VCM;DA;00 01;" +
                "\"Nom;avec \"\"guillemets\"\"\";;12;22 00 01;NO DATA;NO DATA;",
            rows[2],
        )
    }

    @Test
    fun `data contient le payload brut d une reponse positive apres le did`() {
        assertEquals("03", ObdCaptureCsv.positiveResponsePayload("62 01 2C 03"))
        assertEquals("0B B8", ObdCaptureCsv.positiveResponsePayload("62 90 01 0B B8"))
        assertEquals("0B B8", ObdCaptureCsv.positiveResponsePayload("0: 62 90 01 0B B8"))
        assertEquals("C0006FFB", ObdCaptureCsv.positiveResponsePayload("62011cC0006FFB"))
        assertEquals("c0006ffb", ObdCaptureCsv.positiveResponsePayload("62011cc0006ffb"))
        assertEquals("04 BE", ObdCaptureCsv.positiveResponsePayload("62 01 29 04 BE"))
        assertEquals("", ObdCaptureCsv.positiveResponsePayload("62 01 29"))
        assertEquals("", ObdCaptureCsv.positiveResponsePayload("7F 22 31"))
        assertEquals("", ObdCaptureCsv.positiveResponsePayload("NO DATA"))
        assertEquals("", ObdCaptureCsv.positiveResponsePayload(""))
        assertEquals("", ObdCaptureCsv.positiveResponsePayload(null))
        assertEquals(
            "FF F6 D8 40 A0",
            ObdCaptureCsv.positiveResponsePayload(
                "07B 0: 62 01 C6 FF F6 D8 1: 40 A: A0",
            ),
        )
        assertEquals(
            "0B B8",
            ObdCaptureCsv.positiveResponsePayload("0: 62 90 01 0B B8"),
        )
    }

    @Test
    fun `csv neutralise les retours a la ligne dans les messages`() {
        val entry = ObdCaptureLogEntry(
            id = 1,
            timestampMillis = timestamp,
            event = ObdCaptureEvent.CONNECTION,
            result = "erreur",
            message = "ligne1\r\nligne2",
        )
        val csv = ObdCaptureCsv.build(listOf(entry), utc)
        val rows = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(2, rows.size)
        assertTrue(rows[1].contains("ligne1 | ligne2"))
    }
}
