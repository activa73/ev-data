package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdEcu
import com.activa73.evdata.data.telemetry.obd.ObdPrivacyPolicy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import java.util.Locale

data class ObdCaptureParameter(
    val key: String,
    val ecu: ObdEcu,
    val did: Int,
    val name: String,
    val lengthBytes: Int?,
    val status: String,
    val confidence: Int?,
    val requestId: String?,
) {
    val address: Int get() = ecu.code.toInt(16)
    val didHex: String get() = ObdCaptureFormatting.hex4(did)
}

internal const val OBD_LIST_SELECTION_MARKER = "evdata_selection"

data class ObdCaptureImportResult(
    val parameters: List<ObdCaptureParameter>,
    val imported: Int,
    val filtered: Int,
    val ignored: Int,
    val error: String? = null,
    val preselectAll: Boolean = false,
) {
    val message: String
        get() = error ?: (
            "$imported paramètre(s) importé(s), " +
                "$filtered filtré(s) confidentialité, $ignored ignoré(s)."
            )
}

/** Parseur du fichier `pids-29bit.csv` (séparateur virgule, UTF-8 BOM, champs entre guillemets). */
object ObdCaptureParametersCsv {
    fun parse(content: String): ObdCaptureImportResult {
        val rows = parseRows(content)
            .filterNot { row -> row.all { it.isBlank() } }
        if (rows.isEmpty()) {
            return ObdCaptureImportResult(
                parameters = emptyList(),
                imported = 0,
                filtered = 0,
                ignored = 0,
                error = "Fichier CSV vide.",
            )
        }
        val header = rows.first().map { it.trim().removePrefix("\uFEFF").lowercase(Locale.ROOT) }
        val ecuIndex = header.indexOf("ecu")
        val didIndex = header.indexOf("did")
        if (ecuIndex < 0 || didIndex < 0) {
            return ObdCaptureImportResult(
                parameters = emptyList(),
                imported = 0,
                filtered = 0,
                ignored = 0,
                error = "En-tête CSV invalide : colonnes ecu/did manquantes.",
            )
        }
        val requestIndex = header.indexOf("request_id")
        val lengthIndex = header.indexOf("length_bytes")
        val statusIndex = header.indexOf("status")
        val confidenceIndex = header.indexOf("confidence")
        val meaningFrIndex = header.indexOf("meaning_fr")
        val meaningEnIndex = header.indexOf("meaning_en")
        val notesFrIndex = header.indexOf("notes_fr")
        val notesEnIndex = header.indexOf("notes_en")

        var filtered = 0
        var ignored = 0
        var preselectAll = true
        val seenKeys = mutableSetOf<String>()
        val parameters = mutableListOf<ObdCaptureParameter>()

        rows.drop(1).forEach { row ->
            val notesFr = row.getOrNull(notesFrIndex)?.trim().orEmpty()
            val notesEn = row.getOrNull(notesEnIndex)?.trim().orEmpty()
            if (notesFr.equals(OBD_LIST_SELECTION_MARKER, ignoreCase = true) ||
                notesEn.equals(OBD_LIST_SELECTION_MARKER, ignoreCase = true)
            ) {
                preselectAll = true
            }
            val ecuCode = row.getOrNull(ecuIndex)?.trim()?.uppercase(Locale.ROOT).orEmpty()
            val option = ObdCaptureFormatting.ecuOptions.firstOrNull { it.ecu.code == ecuCode }
            if (option == null) {
                ignored++
                return@forEach
            }
            val rawDid = row.getOrNull(didIndex).orEmpty()
            val did = ObdCaptureFormatting.parseDid(rawDid)
            if (did == null) {
                ignored++
                return@forEach
            }
            val requestId = row.getOrNull(requestIndex)?.trim()?.uppercase(Locale.ROOT).orEmpty()
            if (requestId.isNotEmpty() && !requestId.equals(option.ecu.requestId, ignoreCase = true)) {
                ignored++
                return@forEach
            }
            if (ObdPrivacyPolicy.isBlocked(did)) {
                filtered++
                return@forEach
            }
            val key = "${option.ecu.code}-${ObdCaptureFormatting.hex4(did)}"
            if (!seenKeys.add(key)) {
                ignored++
                return@forEach
            }
            val name = row.getOrNull(meaningFrIndex)?.trim().orEmpty()
                .ifBlank { row.getOrNull(meaningEnIndex)?.trim().orEmpty() }
                .ifBlank { ObdCaptureFormatting.hex4(did) }
            val lengthBytes = row.getOrNull(lengthIndex)?.trim()?.toIntOrNull()?.takeIf { it > 0 }
            val status = row.getOrNull(statusIndex)?.trim()?.lowercase(Locale.ROOT)
                ?.takeIf { it.isNotEmpty() } ?: "unknown"
            val confidence = row.getOrNull(confidenceIndex)?.trim()?.toIntOrNull()
            parameters += ObdCaptureParameter(
                key = key,
                ecu = option.ecu,
                did = did,
                name = name,
                lengthBytes = lengthBytes,
                status = status,
                confidence = confidence,
                requestId = requestId.ifEmpty { option.ecu.requestId },
            )
        }

        return ObdCaptureImportResult(
            parameters = parameters,
            imported = parameters.size,
            filtered = filtered,
            ignored = ignored,
            preselectAll = preselectAll,
        )
    }

    private fun parseRows(raw: String): List<List<String>> {
        val text = raw.removePrefix("\uFEFF")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (inQuotes) {
                if (ch == '"') {
                    if (index + 1 < text.length && text[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row += field.toString()
                        field.clear()
                    }
                    '\r' -> {
                        if (index + 1 < text.length && text[index + 1] == '\n') {
                            // Ignoré : la fin de ligne est consommée au '\n' suivant.
                        } else {
                            row += field.toString()
                            field.clear()
                            rows += row
                            row = mutableListOf()
                        }
                    }
                    '\n' -> {
                        row += field.toString()
                        field.clear()
                        rows += row
                        row = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row
        }
        return rows
    }
}

/** Détecte le format d'import selon l'extension du fichier choisi. */
object ObdCaptureParameterImport {
    enum class Format { CSV, CSP }

    fun formatOf(fileName: String?): Format? = when (
        fileName?.substringAfterLast('.', "")?.trim()?.lowercase(Locale.ROOT)
    ) {
        "csv" -> Format.CSV
        "csp" -> Format.CSP
        else -> null
    }

    fun parse(fileName: String?, content: String): ObdCaptureImportResult =
        when (formatOf(fileName)) {
            Format.CSV -> ObdCaptureParametersCsv.parse(content)
            Format.CSP -> ObdCaptureCarScannerCsp.parse(content)
            null -> ObdCaptureImportResult(
                parameters = emptyList(),
                imported = 0,
                filtered = 0,
                ignored = 0,
                error = "Extension non prise en charge (attendu .csv ou .csp).",
            )
        }
}

/** Parseur des relevés Car Scanner `.csp` (tableau JSON de PID UDS 0x22). */
object ObdCaptureCarScannerCsp {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val trailingCodeSuffix = Regex("""\s*\[[0-9A-F]{2}\s+[0-9A-F]{4}]\s*$""", RegexOption.IGNORE_CASE)

    fun parse(content: String): ObdCaptureImportResult {
        val elements = try {
            json.parseToJsonElement(content.removePrefix("\uFEFF")).jsonArray
        } catch (_: Exception) {
            return ObdCaptureImportResult(
                parameters = emptyList(),
                imported = 0,
                filtered = 0,
                ignored = 0,
                error = "Fichier CSP invalide.",
            )
        }
        var filtered = 0
        var ignored = 0
        val seenKeys = mutableSetOf<String>()
        val parameters = mutableListOf<ObdCaptureParameter>()

        elements.forEach { element ->
            val entry = element as? JsonObject
            if (entry == null) {
                ignored++
                return@forEach
            }
            val command = entry.stringField("CMD").uppercase(Locale.ROOT)
            val did = if (command.length == 6 && command.startsWith("22")) {
                ObdCaptureFormatting.parseDid(command.substring(2))
            } else {
                null
            }
            if (did == null) {
                ignored++
                return@forEach
            }
            val header = entry.stringField("HDR").uppercase(Locale.ROOT)
            val option = ObdCaptureFormatting.ecuOptions.firstOrNull { candidate ->
                candidate.ecu.requestId.removePrefix("18").equals(header, ignoreCase = true)
            }
            if (option == null) {
                ignored++
                return@forEach
            }
            if (ObdPrivacyPolicy.isBlocked(did)) {
                filtered++
                return@forEach
            }
            val key = "${option.ecu.code}-${ObdCaptureFormatting.hex4(did)}"
            if (!seenKeys.add(key)) {
                ignored++
                return@forEach
            }
            val name = entry.stringField("NM")
                .ifBlank { entry.stringField("SNM") }
                .replace(trailingCodeSuffix, "")
                .trim()
                .ifBlank { ObdCaptureFormatting.hex4(did) }
            parameters += ObdCaptureParameter(
                key = key,
                ecu = option.ecu,
                did = did,
                name = name,
                lengthBytes = null,
                status = "csp",
                confidence = null,
                requestId = option.ecu.requestId,
            )
        }

        return ObdCaptureImportResult(
            parameters = parameters,
            imported = parameters.size,
            filtered = filtered,
            ignored = ignored,
            preselectAll = true,
        )
    }

    private fun JsonObject.stringField(name: String): String =
        (this[name] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
}

data class ObdCaptureReading(
    val parameterKey: String,
    val timestampMillis: Long,
    val rawValue: String,
    val rawFrame: String,
    val result: String,
)

data class ObdCaptureSeriesEntry(
    val timestampMillis: Long,
    val ecuCode: String,
    val ecuAddress: Int,
    val did: Int,
    val parameterName: String,
    val rawFrame: String,
    val ecuName: String? = null,
    val nrc: Int? = null,
    val durationMs: Long? = null,
    val sentFrame: String? = null,
    val message: String? = null,
)
