package com.activa73.evdata.data.telemetry.obd

/** ECU du bus 29 bits avec son identifiant de requête UDS (référence upstream épinglée). */
enum class ObdEcu(val code: String, val requestId: String) {
    DA("DA", "18DADAF1"),
    DB("DB", "18DADBF1"),
    DC("DC", "18DADCF1"),
    DD("DD", "18DADDF1"),
    DF("DF", "18DADFF1"),
    TWO_D("2D", "18DA2DF1"),
    NINETY_EIGHT("98", "18DA98F1"),
    D4("D4", "18DAD4F1"),
}

data class ObdDid(val ecu: ObdEcu, val did: Int) {
    val hex: String get() = did.toString(16).uppercase().padStart(4, '0')

    override fun toString(): String = "${ecu.code} $hex"
}

/** Statut de fiabilité obligatoire pour chaque DID du registre. */
enum class ObdPidStatus { CONFIRME, PROBABLE, ERRATIQUE, EXCLU }

/** Groupe logique de polling. `WAKE` est toujours interrogé en premier. */
enum class ObdPollGroup { WAKE, DRIVE_FAST, DRIVE_SLOW, CHARGE, DIAG_ONLY }

data class ObdPid(
    val ecu: ObdEcu,
    val did: Int,
    val expectedLengthBytes: Int,
    val status: ObdPidStatus,
    val confidence: Int,
    val unit: String?,
    val labelFr: String,
    /** Référence upstream vérifiée (commit + chemin + statut CSV). */
    val upstreamRef: String,
    val pollGroups: Set<ObdPollGroup>,
    /** Garde-fou de mapping s'il existe (ex. `DA 3048` n'est pas la puissance reçue). */
    val mappingGuard: String? = null,
    val decoder: (List<Int>) -> Double,
) {
    val key: ObdDid get() = ObdDid(ecu, did)
}

enum class ObdRejectReason { EXCLUDED_DID, UNKNOWN_DID, TRUNCATED, INVALID_VALUE }

sealed interface ObdDecodeResult {
    data class Decoded(val pid: ObdPid, val value: Double) : ObdDecodeResult
    data class Rejected(
        val ecu: ObdEcu,
        val did: Int,
        val reason: ObdRejectReason,
        val detail: String? = null,
    ) : ObdDecodeResult
}
