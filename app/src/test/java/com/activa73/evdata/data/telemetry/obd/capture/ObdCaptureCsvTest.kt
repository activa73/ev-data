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
            "20261229-131415_OBDCapture.csv",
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
        assertTrue(rows[2].contains("0xDA;Superviseur DA;012C;22 012C;reponse_positive;;42;22 012C;62 01 2C 03;"))
        assertTrue(rows[3].contains("0xDB;ECU DB;0001;22 0001;aucune_reponse;;1500;22 0001;NO DATA;NO DATA"))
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
        assertTrue(rows[1].contains("0xDB;ECU DB;012C"))
    }

    @Test
    fun `nom de fichier serie continue horodate au format attendu`() {
        assertEquals(
            "20261229-131415_OBDCaptureSeries.csv",
            ObdCaptureCsv.seriesFileName(timestamp, utc),
        )
    }

    @Test
    fun `csv serie continue contient timestamp ecu did nom valeur brute et trame brute`() {
        val entries = listOf(
            ObdCaptureSeriesEntry(
                timestampMillis = timestamp,
                ecuCode = "DB",
                ecuAddress = 0xDB,
                did = 0x9001,
                parameterName = "Charge réelle, pack",
                rawValue = "3000",
                rawFrame = "62 90 01 0B B8",
            ),
            ObdCaptureSeriesEntry(
                timestampMillis = timestamp + 500,
                ecuCode = "DA",
                ecuAddress = 0xDA,
                did = 0xF802,
                parameterName = "VIN",
                rawValue = "123",
                rawFrame = "62 F8 02 7B",
            ),
            ObdCaptureSeriesEntry(
                timestampMillis = timestamp + 1_000,
                ecuCode = "DA",
                ecuAddress = 0xDA,
                did = 0x0001,
                parameterName = "Nom;avec \"guillemets\"",
                rawValue = "",
                rawFrame = "NO DATA",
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
            "2026-12-29T13:14:15Z;DB;9001;Charge réelle, pack;3000;62 90 01 0B B8",
            rows[1],
        )
        assertTrue(rows[2].contains(";DA;0001;\"Nom;avec \"\"guillemets\"\"\";;NO DATA"))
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
