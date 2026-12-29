package com.activa73.evdata.data.telemetry.obd

import kotlinx.coroutines.flow.StateFlow

/**
 * Passerelle UI vers le provider OBD, sans exposer le superviseur SPP ni le transport.
 * Seul le provider OBD (déjà autorisé à utiliser le superviseur) l'implémente.
 */
interface ObdDiagnosticsGateway {
    val connectionState: StateFlow<ObdConnectionState>

    suspend fun resetCircuitBreaker()
}
