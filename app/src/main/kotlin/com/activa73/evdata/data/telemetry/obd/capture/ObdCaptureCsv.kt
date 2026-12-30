package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ObdCaptureCsv {
    const val HEADER =
        "horodatage;evenement;nom_calculateur;adresse_ecu;did;nom_parametre;nrc;duree_ms;trame_envoyee;trame_recue;message;data"
    const val SERIES_HEADER = HEADER
    const val CONTINUOUS_EVENT = "lecture_continue"

    private val timestampFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    private val POSITIVE_RESPONSE_PREFIX = Regex(
        "^(?:\\d+\\s*:\\s*)?62(?:\\s*[0-9A-F]){4}",
        RegexOption.IGNORE_CASE,
    )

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
                    entry.ecuName.orEmpty(),
                    entry.ecuAddress?.let(ObdCaptureFormatting::formatEcuAddress).orEmpty(),
                    entry.did?.let(ObdCaptureFormatting::hex4).orEmpty(),
                    entry.parameterName.orEmpty(),
                    entry.nrc?.let(ObdCaptureFormatting::hex2).orEmpty(),
                    entry.durationMs?.toString().orEmpty(),
                    entry.sentFrame.orEmpty(),
                    entry.receivedFrame.orEmpty(),
                    entry.message.orEmpty(),
                    positiveResponsePayload(entry.receivedFrame),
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
                    CONTINUOUS_EVENT,
                    entry.ecuName ?: ObdCaptureFormatting.ecuName(entry.ecuAddress),
                    ObdCaptureFormatting.formatEcuAddress(entry.ecuAddress),
                    ObdCaptureFormatting.hex4(entry.did),
                    entry.parameterName,
                    entry.nrc?.let(ObdCaptureFormatting::hex2).orEmpty(),
                    entry.durationMs?.toString().orEmpty(),
                    entry.sentFrame.orEmpty(),
                    entry.rawFrame,
                    entry.message.orEmpty(),
                    positiveResponsePayload(entry.rawFrame),
                )
                append(row.joinToString(";") { escapeCsv(it) })
                appendLine()
            }
    }

    private fun timestamp(timestampMillis: Long, zoneId: ZoneId): String =
        timestampFormatter.format(Instant.ofEpochMilli(timestampMillis).atZone(zoneId))

    /** Payload brut après `62 <DID>` d'une réponse positive ; vide sinon. */
    internal fun positiveResponsePayload(receivedFrame: String?): String {
        val frame = receivedFrame?.trim().orEmpty()
        if (frame.isEmpty()) return ""
        val match = POSITIVE_RESPONSE_PREFIX.find(frame) ?: return ""
        return frame.substring(match.range.last + 1).trim()
    }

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
