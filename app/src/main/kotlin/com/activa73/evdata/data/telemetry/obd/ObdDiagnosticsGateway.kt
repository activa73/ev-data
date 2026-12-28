package com.activa73.evdata.data.telemetry.obd

import kotlinx.coroutines.flow.StateFlow

/**
 * Résultat du diagnostic local `DIAG_ALL`.
 * Les lignes restent en mémoire pour l'affichage uniquement : aucune persistance,
 * aucun export et aucun envoi cloud.
 */
data class ObdLocalDiagnostic(
    val lines: List<String>,
    val readCount: Int,
    val totalCount: Int,
    val unavailableReason: String? = null,
) {
    val isSuccess: Boolean get() = unavailableReason == null
}

/**
 * Passerelle UI vers le provider OBD, sans exposer le superviseur SPP ni le transport.
 * Seul le provider OBD (déjà autorisé à utiliser le superviseur) l'implémente.
 */
interface ObdDiagnosticsGateway {
    val connectionState: StateFlow<ObdConnectionState>

    suspend fun resetCircuitBreaker()

    /** Lit le profil `DIAG_ALL` en local, hors persistance et hors cloud. */
    suspend fun runLocalDiagnostic(): ObdLocalDiagnostic
}
