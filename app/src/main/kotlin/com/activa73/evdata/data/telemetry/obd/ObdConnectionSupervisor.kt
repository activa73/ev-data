package com.activa73.evdata.data.telemetry.obd

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.min

enum class ObdConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    OCCUPIED,
    UNAVAILABLE,
}

data class ObdConnectionState(
    val status: ObdConnectionStatus,
    val macAddress: String? = null,
    val detail: String? = null,
)

data class ObdBackoffPolicy(
    val failureThreshold: Int = 3,
    val baseBackoffMs: Long = 1_000L,
    val maxBackoffMs: Long = 30_000L,
    val circuitOpenMs: Long = 60_000L,
) {
    init {
        require(failureThreshold >= 1) { "failureThreshold doit être >= 1" }
        require(baseBackoffMs > 0) { "baseBackoffMs doit être > 0" }
        require(maxBackoffMs >= baseBackoffMs) { "maxBackoffMs doit être >= baseBackoffMs" }
        require(circuitOpenMs > 0) { "circuitOpenMs doit être > 0" }
    }

    fun backoffMs(consecutiveFailures: Int): Long {
        if (consecutiveFailures <= 0) return 0L
        var value = baseBackoffMs
        repeat((consecutiveFailures - 1).coerceAtMost(20)) {
            value = if (value > maxBackoffMs / 2) maxBackoffMs else value * 2
        }
        return min(value, maxBackoffMs)
    }
}

fun interface ObdTransportFactory {
    fun create(macAddress: String): ObdTransport
}

fun interface ObdTimeProvider {
    fun nowMillis(): Long
}

object SystemObdTimeProvider : ObdTimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

sealed interface ObdSupervisorResult<out T> {
    data class Success<T>(val value: T) : ObdSupervisorResult<T>

    /** Un autre appel détient déjà le transport dans cette application. */
    data object Occupied : ObdSupervisorResult<Nothing>

    data class Unavailable(
        val reason: String,
        val retryAfterMs: Long? = null,
    ) : ObdSupervisorResult<Nothing>
}

/**
 * Point d'accès unique au dongle OBD : un seul socket SPP à la fois, reconnexion
 * contrôlée par backoff exponentiel et circuit breaker.
 */
class ObdConnectionSupervisor(
    private val transportFactory: ObdTransportFactory,
    private val policy: ObdBackoffPolicy = ObdBackoffPolicy(),
    private val timeProvider: ObdTimeProvider = SystemObdTimeProvider,
    private val timeouts: ObdTransportTimeouts = ObdTransportTimeouts(),
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(ObdConnectionState(ObdConnectionStatus.DISCONNECTED))
    val state: StateFlow<ObdConnectionState> = _state.asStateFlow()

    private var activeTransport: ObdTransport? = null
    private var activeSession: ObdElm327Session? = null
    private var activeMac: String? = null
    private var lastRequestedMac: String? = null
    private var consecutiveFailures = 0
    private var nextAttemptAtMillis = 0L
    private var circuitOpenUntilMillis = 0L

    suspend fun <T> withConnection(
        macAddress: String,
        block: suspend (ObdElm327Session) -> T,
    ): ObdSupervisorResult<T> {
        val normalizedMac = macAddress.trim().uppercase()
        if (normalizedMac.isEmpty()) {
            return ObdSupervisorResult.Unavailable("Adresse MAC OBD manquante")
        }
        if (!mutex.tryLock()) {
            return ObdSupervisorResult.Occupied
        }
        try {
            val now = timeProvider.nowMillis()
            if (lastRequestedMac != normalizedMac) {
                if (activeSession != null) closeActive()
                resetFailureState()
                lastRequestedMac = normalizedMac
            }
            var session = activeSession
            if (session != null && activeMac != normalizedMac) {
                closeActive()
                session = null
            }

            if (session == null) {
                val circuitRemaining = circuitOpenUntilMillis - now
                if (circuitRemaining > 0) {
                    val reason = "Circuit OBD ouvert après $consecutiveFailures échec(s)"
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.UNAVAILABLE,
                        macAddress = normalizedMac,
                        detail = reason,
                    )
                    return ObdSupervisorResult.Unavailable(reason, circuitRemaining)
                }
                val backoffRemaining = nextAttemptAtMillis - now
                if (backoffRemaining > 0) {
                    val reason = "Reconnexion OBD différée (backoff)"
                    return ObdSupervisorResult.Unavailable(reason, backoffRemaining)
                }

                _state.value = ObdConnectionState(
                    status = ObdConnectionStatus.CONNECTING,
                    macAddress = normalizedMac,
                )
                val transport = transportFactory.create(normalizedMac)
                try {
                    transport.connect()
                    val newSession = ObdElm327Session(
                        transport = transport,
                        timeouts = timeouts,
                        sleep = sleep,
                    )
                    newSession.initialize()
                    activeTransport = transport
                    activeSession = newSession
                    activeMac = normalizedMac
                    resetFailureState()
                    session = newSession
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.CONNECTED,
                        macAddress = normalizedMac,
                    )
                } catch (error: CancellationException) {
                    disconnectQuietly(transport)
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.DISCONNECTED,
                        macAddress = normalizedMac,
                    )
                    throw error
                } catch (error: ObdTransportException) {
                    disconnectQuietly(transport)
                    val retryAfter = recordFailure(timeProvider.nowMillis())
                    _state.value = ObdConnectionState(
                        status = if (error.failure == ObdTransportFailure.OCCUPIED) {
                            ObdConnectionStatus.OCCUPIED
                        } else {
                            ObdConnectionStatus.UNAVAILABLE
                        },
                        macAddress = normalizedMac,
                        detail = error.message,
                    )
                    return ObdSupervisorResult.Unavailable(
                        reason = error.message ?: "Connexion OBD indisponible",
                        retryAfterMs = retryAfter,
                    )
                } catch (error: Exception) {
                    disconnectQuietly(transport)
                    val wrapped = ObdTransportException(
                        ObdTransportFailure.CONNECT_FAILED,
                        "Échec de connexion OBD : ${error.message ?: "erreur inconnue"}",
                        error,
                    )
                    val retryAfter = recordFailure(timeProvider.nowMillis())
                    _state.value = ObdConnectionState(
                        status = ObdConnectionStatus.UNAVAILABLE,
                        macAddress = normalizedMac,
                        detail = wrapped.message,
                    )
                    return ObdSupervisorResult.Unavailable(
                        reason = wrapped.message ?: "Connexion OBD indisponible",
                        retryAfterMs = retryAfter,
                    )
                }
            }

            return try {
                val value = block(session)
                ObdSupervisorResult.Success(value)
            } catch (error: CancellationException) {
                closeActive()
                _state.value = ObdConnectionState(
                    status = ObdConnectionStatus.DISCONNECTED,
                    macAddress = normalizedMac,
                )
                throw error
            } catch (error: ObdTransportException) {
                closeActive()
                val retryAfter = recordFailure(timeProvider.nowMillis())
                _state.value = ObdConnectionState(
                    status = if (error.failure == ObdTransportFailure.OCCUPIED) {
                        ObdConnectionStatus.OCCUPIED
                    } else {
                        ObdConnectionStatus.UNAVAILABLE
                    },
                    macAddress = normalizedMac,
                    detail = error.message,
                )
                ObdSupervisorResult.Unavailable(
                    reason = error.message ?: "Lien OBD interrompu",
                    retryAfterMs = retryAfter,
                )
            }
        } finally {
            mutex.unlock()
        }
    }

    suspend fun disconnect() {
        mutex.withLock {
            closeActive()
            _state.value = ObdConnectionState(ObdConnectionStatus.DISCONNECTED)
        }
    }

    /**
     * Réinitialise le compteur d'échecs, le backoff et le circuit breaker.
     * À appeler lors d'un déclenchement manuel depuis les réglages.
     */
    suspend fun resetCircuitBreaker() {
        mutex.withLock {
            resetFailureState()
            if (_state.value.status == ObdConnectionStatus.UNAVAILABLE ||
                _state.value.status == ObdConnectionStatus.OCCUPIED
            ) {
                _state.value = ObdConnectionState(ObdConnectionStatus.DISCONNECTED)
            }
        }
    }

    private fun resetFailureState() {
        consecutiveFailures = 0
        nextAttemptAtMillis = 0L
        circuitOpenUntilMillis = 0L
    }

    private fun recordFailure(nowMillis: Long): Long {
        consecutiveFailures += 1
        val backoff = policy.backoffMs(consecutiveFailures)
        nextAttemptAtMillis = nowMillis + backoff
        if (consecutiveFailures >= policy.failureThreshold) {
            circuitOpenUntilMillis = nowMillis + maxOf(policy.circuitOpenMs, backoff)
            nextAttemptAtMillis = maxOf(nextAttemptAtMillis, circuitOpenUntilMillis)
        }
        return maxOf(nextAttemptAtMillis, circuitOpenUntilMillis) - nowMillis
    }

    private suspend fun closeActive() {
        val transport = activeTransport
        activeTransport = null
        activeSession = null
        activeMac = null
        if (transport != null) disconnectQuietly(transport)
    }

    private suspend fun disconnectQuietly(transport: ObdTransport) {
        withContext(NonCancellable) {
            try {
                transport.disconnect()
            } catch (_: Exception) {
                // Nettoyage best-effort : un socket déjà fermé ne doit pas masquer l'erreur.
            }
        }
    }
}
