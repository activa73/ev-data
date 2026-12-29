package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ObdCaptureCsv {
    const val HEADER =
        "horodatage;evenement;adresse_ecu;nom_calculateur;did;requete;resultat;nrc;duree_ms;trame_envoyee;trame_recue;message"
    const val SERIES_HEADER =
        "horodatage;ecu;did;nom_parametre;valeur_brute;trame_brute"

    private val timestampFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    fun fileName(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val value = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return "${fileNameFormatter.format(value)}_OBDCapture.csv"
    }

    fun seriesFileName(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val value = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return "${fileNameFormatter.format(value)}_OBDCaptureSeries.csv"
    }

    fun build(
        entries: List<ObdCaptureLogEntry>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = buildString {
        append('\uFEFF')
        appendLine(HEADER)
        entries
            .filterNot { entry -> entry.did?.let(ObdPrivacyPolicy::isBlocked) == true }
            .forEach { entry ->
                val row = listOf(
                    timestamp(entry.timestampMillis, zoneId),
                    entry.event.csvValue,
                    entry.ecuAddress?.let(ObdCaptureFormatting::formatEcuAddress).orEmpty(),
                    entry.ecuName.orEmpty(),
                    entry.did?.let(ObdCaptureFormatting::hex4).orEmpty(),
                    entry.request.orEmpty(),
                    entry.result,
                    entry.nrc?.let(ObdCaptureFormatting::hex2).orEmpty(),
                    entry.durationMs?.toString().orEmpty(),
                    entry.sentFrame.orEmpty(),
                    entry.receivedFrame.orEmpty(),
                    entry.message.orEmpty(),
                )
                append(row.joinToString(";") { escapeCsv(it) })
                appendLine()
            }
    }

    fun buildSeries(
        entries: List<ObdCaptureSeriesEntry>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = buildString {
        append('\uFEFF')
        appendLine(SERIES_HEADER)
        entries
            .filterNot { ObdPrivacyPolicy.isBlocked(it.did) }
            .forEach { entry ->
                val row = listOf(
                    timestamp(entry.timestampMillis, zoneId),
                    entry.ecuCode,
                    ObdCaptureFormatting.hex4(entry.did),
                    entry.parameterName,
                    entry.rawValue,
                    entry.rawFrame,
                )
                append(row.joinToString(";") { escapeCsv(it) })
                appendLine()
            }
    }

    private fun timestamp(timestampMillis: Long, zoneId: ZoneId): String =
        timestampFormatter.format(Instant.ofEpochMilli(timestampMillis).atZone(zoneId))

    private fun escapeCsv(raw: String): String {
        val cleaned = raw
            .replace("\r\n", " | ")
            .replace('\r', ' ')
            .replace('\n', ' ')
        val needsQuotes = cleaned.any { it == ';' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }
}
