package com.activa73.evdata.data.telemetry.obd

/**
 * DIDs qui ne doivent jamais être interrogés, journalisés, exportés ni publiés.
 *
 * Sources : `renault-5-e-tech-obd@ea656e8` :
 * - `tools/check_privacy.py` (`PRIVATE_IDS`, appliqués à tous les ECUs par prudence) ;
 * - `docs/fr/04-findings.md` (VIN `F802` et historique des dix dernières charges).
 */
object ObdPrivacyPolicy {
    const val UPSTREAM_COMMIT = "ea656e83665bd3220822ccefd25b4c9c0f3468b5"

    val blockedDids: Set<Int> = buildSet {
        // Identifiants véhicule / batterie / blocs opaques (check_privacy.py).
        addAll(
            listOf(
                0xF190, 0xF802, 0xF18C, 0xF010, 0xFE08, 0xFE0A,
                0x901B, 0x901C, 0x901D, 0x925E, 0x9282, 0x4B3A,
                0xFD00, 0xFD01, 0xFD02, 0xFD03, 0xFD04,
                0x0112, 0xF1F0, 0x0901, 0xF1F3,
                0x1215, 0x1220, 0x1230, 0x1235, 0x1240,
                0xFD10, 0xFD11, 0xFD12, 0xFD13, 0xFD14, 0xFD15, 0xFD16, 0xFD20,
                0x91D1, 0x91D2, 0x91FF,
                0x4BA0, 0x4BA1, 0x4BA2, 0x4BA3,
                0x5070, 0x5071, 0x5072, 0x5073, 0x5074, 0x5075,
            ),
        )
        // Historique des dix dernières charges (DA) et événements de prise AC.
        addAll(
            listOf(
                0x01C5, 0x01C7, 0x01CE, 0x01D0, 0x01D3, 0x01D5, 0x01D7, 0x01DB,
                0x3063, 0x3064, 0x3065, 0x3068, 0x3069, 0x306A, 0x306B, 0x306C,
                0x306D, 0x306E, 0x3070, 0x308D, 0x30C4,
                0x5003, 0x5005, 0x5006, 0x5007, 0x5008, 0x5009,
            ),
        )
        // Historique d'usage batterie (plages 926E..9278).
        for (did in 0x926E..0x9278) add(did)
    }

    fun isBlocked(did: Int): Boolean = did in blockedDids
}

/** Formatage local des diagnostics OBD, avec caviardage des DIDs bloqués. */
object ObdDiagnosticFormatter {
    fun formatRawResponse(ecu: ObdEcu, response: ObdUdsResponse): String = when (response) {
        is ObdUdsResponse.Data -> {
            val label = "${ecu.code} ${hex4(response.did)}"
            if (ObdPrivacyPolicy.isBlocked(response.did)) {
                "$label: [DID bloqué — confidentiel]"
            } else {
                val payload = response.payload.joinToString(" ") { hex2(it) }
                "$label: $payload".trimEnd()
            }
        }
        ObdUdsResponse.NoData -> "${ecu.code}: NO DATA"
        is ObdUdsResponse.NegativeResponse ->
            "${ecu.code}: 7F ${hex2(response.service)} ${hex2(response.nrc)}"
        is ObdUdsResponse.Error -> "${ecu.code}: ERROR (${response.reason})"
        is ObdUdsResponse.Malformed -> "${ecu.code}: MALFORMED (${response.reason})"
    }

    fun formatDecoded(result: ObdDecodeResult): String = when (result) {
        is ObdDecodeResult.Decoded -> {
            val unit = result.pid.unit?.let { " $it" }.orEmpty()
            "${result.pid.key}: ${result.value}$unit"
        }
        is ObdDecodeResult.Rejected -> {
            val label = "${result.ecu.code} ${hex4(result.did)}"
            if (ObdPrivacyPolicy.isBlocked(result.did)) {
                "$label: [DID bloqué — confidentiel]"
            } else {
                "$label: REJETÉ (${result.reason})"
            }
        }
    }

    fun hex4(value: Int): String = value.toString(16).uppercase().padStart(4, '0')
    fun hex2(value: Int): String = value.toString(16).uppercase().padStart(2, '0')
}
