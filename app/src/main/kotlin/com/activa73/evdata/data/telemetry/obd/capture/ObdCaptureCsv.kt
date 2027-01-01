package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import com.activa73.evdata.data.telemetry.obd.ObdUdsDecoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ObdCaptureCsv {
    const val HEADER =
        "horodatage;evenement;nom_calculateur;adresse_ecu;did;nom_parametre;nrc;duree_ms;trame_envoyee;trame_recue;message;data"
    const val SERIES_HEADER = HEADER
    const val CONTINUOUS_EVENT = "lecture_continue"
    const val PARAMETERS_HEADER =
        "ecu,request_id,did,length_bytes,status,confidence,evidence,meaning_en,meaning_fr," +
            "decoding_en,decoding_fr,example,notes_en,notes_fr"

    private val timestampFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    fun fileName(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val value = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return "${fileNameFormatter.format(value)}.csv"
    }

    fun seriesFileName(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val value = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return "${fileNameFormatter.format(value)}.csv"
    }

    fun selectionFileName(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val value = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return "${fileNameFormatter.format(value)}_Input_liste.csv"
    }

    /** Nom de la liste de paramètres jointe à un export, sur la même base que le CSV de capture. */
    fun attachedSelectionFileName(csvFileName: String): String =
        "${csvFileName.removeSuffix(".csv")}_Input_liste.csv"

    fun buildParameterSelection(parameters: List<ObdCaptureParameter>): String = buildString {
        append('\uFEFF')
        appendLine(PARAMETERS_HEADER)
        parameters
            .filterNot { parameter -> ObdPrivacyPolicy.isBlocked(parameter.did) }
            .forEach { parameter ->
                val row = listOf(
                    parameter.ecu.code,
                    parameter.requestId.orEmpty().ifEmpty { parameter.ecu.requestId },
                    parameter.didHex,
                    parameter.lengthBytes?.toString().orEmpty(),
                    parameter.status,
                    parameter.confidence?.toString().orEmpty(),
                    "",
                    "",
                    parameter.name,
                    "",
                    "",
                    "",
                    "",
                    OBD_LIST_SELECTION_MARKER,
                )
                append(row.joinToString(",") { escapeCommaCsv(it) })
                appendLine()
            }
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
                    entry.ecuAddress?.let(ObdCaptureFormatting::hex2).orEmpty(),
                    entry.did?.let(::formatDid).orEmpty(),
                    entry.parameterName.orEmpty(),
                    entry.nrc?.let(ObdCaptureFormatting::hex2).orEmpty(),
                    entry.durationMs?.toString().orEmpty(),
                    formatSentFrame(entry.sentFrame),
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
                    ObdCaptureFormatting.hex2(entry.ecuAddress),
                    formatDid(entry.did),
                    entry.parameterName,
                    entry.nrc?.let(ObdCaptureFormatting::hex2).orEmpty(),
                    entry.durationMs?.toString().orEmpty(),
                    formatSentFrame(entry.sentFrame),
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

    private fun formatDid(did: Int): String {
        val hex = ObdCaptureFormatting.hex4(did)
        return "${hex.substring(0, 2)} ${hex.substring(2, 4)}"
    }

    private fun formatSentFrame(raw: String?): String {
        val hex = raw.orEmpty()
            .uppercase(Locale.ROOT)
            .filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.isEmpty()) return ""
        return hex.chunked(2).joinToString(" ")
    }

    /** Payload brut après `62 <DID>` d'une réponse positive ; vide sinon. */
    internal fun positiveResponsePayload(receivedFrame: String?): String {
        val frame = receivedFrame?.trim().orEmpty()
        if (frame.isEmpty()) return ""
        val normalized = ObdUdsDecoder.stripLineNumbers(frame.replace(">", " "))
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalized.isEmpty()) return ""
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }.toMutableList()
        if (tokens.isEmpty()) return ""

        // En-tête CAN (11 bits sur 3 caractères ou 29 bits sur 8) éventuel.
        if (tokens.first().let { it.length == 3 || it.length == 8 } &&
            tokens.first().all(::isHexChar)
        ) {
            tokens.removeAt(0)
        }
        if (tokens.size >= 2 &&
            tokens[0].length == 2 &&
            tokens[0].all(::isHexChar) &&
            tokens[1].startsWith("62", ignoreCase = true)
        ) {
            // Octet de longueur ISO-TP simple devant la réponse.
            tokens.removeAt(0)
        }
        if (tokens.isEmpty()) return ""
        val first = tokens[0]
        if (!first.all(::isHexChar)) return ""
        if (first.length >= 6 && first.startsWith("62", ignoreCase = true)) {
            return first.substring(6)
        }
        if (!first.equals("62", ignoreCase = true)) return ""
        if (tokens.size < 3) return ""
        val didLow = tokens[1]
        if (didLow.length == 4 && didLow.all(::isHexChar)) {
            return tokens.drop(2).joinToString(" ")
        }
        if (didLow.length != 2 || !didLow.all(::isHexChar)) return ""
        if (tokens[2].length != 2 || !tokens[2].all(::isHexChar)) return ""
        return tokens.drop(3).joinToString(" ")
    }

    private fun isHexChar(ch: Char): Boolean =
        ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'

    private fun escapeCommaCsv(raw: String): String {
        val cleaned = raw
            .replace("\r\n", " ")
            .replace('\r', ' ')
            .replace('\n', ' ')
        val needsQuotes = cleaned.any { it == ',' || it == '"' }
        return if (needsQuotes) "\"${cleaned.replace("\"", "\"\"")}\"" else cleaned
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
