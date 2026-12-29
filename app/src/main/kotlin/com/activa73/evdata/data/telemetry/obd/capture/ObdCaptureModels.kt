package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import java.util.Locale

enum class ObdCaptureEvent(val csvValue: String) {
    CONNECTION("connexion"),
    SCAN_ADDRESS("scan_adresse"),
    QUERY("requete_uds22"),
    ERROR("erreur"),
}

data class ObdCaptureLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val event: ObdCaptureEvent,
    val ecuAddress: Int? = null,
    val ecuName: String? = null,
    val did: Int? = null,
    val request: String? = null,
    val result: String,
    val nrc: Int? = null,
    val durationMs: Long? = null,
    val sentFrame: String? = null,
    val receivedFrame: String? = null,
    val message: String? = null,
)

data class ObdCaptureState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val scanning: Boolean = false,
    val scanProgress: Int = 0,
    val scanTotal: Int = 256,
    val logs: List<ObdCaptureLogEntry> = emptyList(),
    val message: String? = null,
)

data class ObdCaptureCsvExport(
    val fileName: String,
    val content: String,
)

object ObdCaptureFormatting {
    const val SCAN_DID = 0x012C

    private val knownEcuNames = mapOf(
        0xDA to "Superviseur DA",
        0xDB to "ECU DB",
        0xDC to "ECU DC",
        0xDD to "ECU DD",
        0xDF to "ECU DF",
        0x2D to "Calculateur de frein",
        0x98 to "ECU 98",
        0xD4 to "ECU D4",
    )

    fun ecuName(address: Int): String =
        knownEcuNames[address] ?: "Inconnu"

    fun parseHexByte(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("0x").removePrefix("0X").uppercase(Locale.ROOT)
        if (cleaned.isEmpty() || cleaned.length > 2) return null
        if (cleaned.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
        return cleaned.toIntOrNull(16)
    }

    fun parseDid(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("0x").removePrefix("0X").uppercase(Locale.ROOT)
        if (cleaned.isEmpty() || cleaned.length > 4) return null
        if (cleaned.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
        return cleaned.toIntOrNull(16)
    }

    fun hex2(value: Int): String = value.toString(16).uppercase(Locale.ROOT).padStart(2, '0')

    fun hex4(value: Int): String = value.toString(16).uppercase(Locale.ROOT).padStart(4, '0')

    fun formatEcuAddress(address: Int): String = "0x${hex2(address)}"

    fun formatResponse(response: ObdUdsResponse): String = when (response) {
        is ObdUdsResponse.Data -> {
            val payload = response.payload.joinToString(" ") { hex2(it) }
            buildString {
                append("62 ")
                append(hex4(response.did))
                if (payload.isNotEmpty()) {
                    append(' ')
                    append(payload)
                }
            }
        }
        ObdUdsResponse.NoData -> "NO DATA"
        is ObdUdsResponse.NegativeResponse ->
            "7F ${hex2(response.service)} ${hex2(response.nrc)}"
        is ObdUdsResponse.Error -> "ERROR (${response.reason})"
        is ObdUdsResponse.Malformed -> "MALFORMED (${response.reason})"
    }

    fun resultOf(response: ObdUdsResponse): String = when (response) {
        is ObdUdsResponse.Data -> "reponse_positive"
        is ObdUdsResponse.NegativeResponse -> "reponse_negative"
        ObdUdsResponse.NoData -> "aucune_reponse"
        is ObdUdsResponse.Error -> if (response.reason.contains("timeout", ignoreCase = true)) {
            "timeout"
        } else {
            "erreur"
        }
        is ObdUdsResponse.Malformed -> "erreur"
    }

    fun nrcOf(response: ObdUdsResponse): Int? =
        (response as? ObdUdsResponse.NegativeResponse)?.nrc
}
