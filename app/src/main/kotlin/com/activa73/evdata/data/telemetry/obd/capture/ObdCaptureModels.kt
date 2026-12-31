package com.activa73.evdata.data.telemetry.obd.capture

import com.activa73.evdata.data.telemetry.obd.ObdEcu
import com.activa73.evdata.data.telemetry.obd.ObdUdsResponse
import java.math.BigInteger
import java.util.Locale

enum class ObdCaptureEvent(val csvValue: String) {
    CONNECTION("connexion"),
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
    val parameterName: String? = null,
    val request: String? = null,
    val result: String,
    val nrc: Int? = null,
    val durationMs: Long? = null,
    val sentFrame: String? = null,
    val receivedFrame: String? = null,
    val message: String? = null,
)

/** Durée théorique entre deux lectures d'un même paramètre pour un cycle complet. */
internal fun sameParameterPeriodMs(intervalMs: Long, parameterCount: Int): Long? =
    if (intervalMs <= 0L || parameterCount <= 0) null else intervalMs * parameterCount

data class ObdCaptureState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val logs: List<ObdCaptureLogEntry> = emptyList(),
    val message: String? = null,
    val parameters: List<ObdCaptureParameter> = emptyList(),
    val selectedParameterKeys: Set<String> = emptySet(),
    val importMessage: String? = null,
    val continuous: Boolean = false,
    val intervalMs: Long = 80L,
    val manualResult: String? = null,
    val manualSentFrame: String? = null,
    val manualReceivedFrame: String? = null,
    val latestReadings: Map<String, ObdCaptureReading> = emptyMap(),
    val seriesCount: Int = 0,
    val seriesDurationMs: Long = 0L,
    val seriesTruncated: Boolean = false,
)

data class ObdCaptureEcuOption(
    val ecu: ObdEcu,
    val name: String,
) {
    val address: Int get() = ecu.code.toInt(16)
    val displayLabel: String get() = ecu.code
}

data class ObdCaptureCsvExport(
    val fileName: String,
    val content: String,
)

data class ObdCaptureAudioExport(
    val fileName: String,
    val sourcePath: String,
)

data class ObdCaptureGpsExport(
    val fileName: String,
    val sourcePath: String,
)

object ObdCaptureFormatting {
    val ecuOptions: List<ObdCaptureEcuOption> = listOf(
        ObdCaptureEcuOption(ObdEcu.DA, "EVC-HCM-VCM"),
        ObdCaptureEcuOption(ObdEcu.DB, "LBC (HEV)"),
        ObdCaptureEcuOption(ObdEcu.DC, "LBC2"),
        ObdCaptureEcuOption(ObdEcu.DD, "Supervisor-DCDC"),
        ObdCaptureEcuOption(ObdEcu.DF, "INV-ME"),
        ObdCaptureEcuOption(ObdEcu.TWO_D, "ABS control unit"),
        ObdCaptureEcuOption(ObdEcu.NINETY_EIGHT, "HVAC 2"),
        ObdCaptureEcuOption(ObdEcu.D4, "S-GW4"),
    )

    private val ecuByAddress = ecuOptions.associateBy { it.address }

    fun ecuOption(address: Int): ObdCaptureEcuOption? = ecuByAddress[address]

    fun ecuName(address: Int): String = ecuOption(address)?.name ?: "Inconnu"

    fun parseDid(raw: String): Int? {
        val cleaned = raw.trim().removePrefix("0x").removePrefix("0X").uppercase(Locale.ROOT)
        if (cleaned.isEmpty() || cleaned.length > 4) return null
        if (cleaned.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
        return cleaned.toIntOrNull(16)
    }

    fun hex2(value: Int): String = value.toString(16).uppercase(Locale.ROOT).padStart(2, '0')

    fun hex4(value: Int): String = value.toString(16).uppercase(Locale.ROOT).padStart(4, '0')

    fun formatEcuAddress(address: Int): String = "0x${hex2(address)}"

    /** Formate une trame hexadécimale en octets séparés par des espaces. */
    fun formatHexBytes(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val tokens = trimmed.split(Regex("\\s+"))
        val isHexFrame = tokens.all { token ->
            token.isNotEmpty() &&
                token.length % 2 == 0 &&
                token.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        }
        if (!isHexFrame) return trimmed
        return tokens.joinToString(" ") { token ->
            token.uppercase(Locale.ROOT).chunked(2).joinToString(" ")
        }
    }

    fun formatResponse(response: ObdUdsResponse): String = when (response) {
        is ObdUdsResponse.Data -> {
            val payload = response.payload.joinToString(" ") { hex2(it) }
            buildString {
                append("62 ")
                append(hex2((response.did shr 8) and 0xFF))
                append(' ')
                append(hex2(response.did and 0xFF))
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

    /** Valeur brute = entier non signé big-endian des octets de données (1 à 8 octets). */
    fun rawValue(response: ObdUdsResponse): String {
        val payload = (response as? ObdUdsResponse.Data)?.payload ?: return ""
        if (payload.isEmpty() || payload.size > 8) return ""
        val bytes = ByteArray(payload.size) { index -> payload[index].toByte() }
        return BigInteger(1, bytes).toString()
    }
}
