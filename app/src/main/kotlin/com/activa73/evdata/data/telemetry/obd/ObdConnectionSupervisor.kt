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

/** Motif lisible de l'état courant, indépendant du texte de l'erreur. */
enum class ObdConnectionIssue {
    NONE,
    DEVICE_NOT_FOUND,
    CONNECT_FAILED,
    OCCUPIED,
    BACKOFF,
    CIRCUIT_OPEN,
    PERMISSION_DENIED,
    BLUETOOTH_DISABLED,
    TIMEOUT,
    IO_ERROR,
    PROTOCOL_ERROR,
    CAPTURE_ACTIVE,
}

data class ObdConnectionState(
    val status: ObdConnectionStatus,
    val macAddress: String? = null,
    val detail: String? = null,
    val issue: ObdConnectionIssue = ObdConnectionIssue.NONE,
    /** Délai avant nouvelle tentative lorsque l'état est différé. */
    val retryAfterMs: Long? = null,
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
    private val deviceAccess: ObdDeviceAccess = ObdDeviceAccess(),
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

    init {
        deviceAccess.registerStandardReleaser { macAddress -> detachForCapture(macAddress) }
    }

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
            if (deviceAccess.isCaptureActive()) {
                val reason = "Capture OBD en cours"
                _state.value = ObdConnectionState(
                    status = ObdConnectionStatus.UNAVAILABLE,
                    macAddress = normalizedMac,
                    detail = reason,
                    issue = ObdConnectionIssue.CAPTURE_ACTIVE,
                )
                return ObdSupervisorResult.Unavailable(reason)
            }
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
                        issue = ObdConnectionIssue.CIRCUIT_OPEN,
                        retryAfterMs = circuitRemaining,
                    )
                    return ObdSupervisorResult.Unavailable(reason, circuitRemaining)
                }
                val backoffRemaining = nextAttemptAtMillis - now
                if (backoffRemaining > 0) {
                    val current = _state.value
                    val occupied = current.status == ObdConnectionStatus.OCCUPIED &&
                        current.issue == ObdConnectionIssue.OCCUPIED
                    val reason = if (occupied) {
                        current.detail ?: "Dongle OBD occupé par un autre appareil"
                    } else {
                        "Reconnexion OBD différée (backoff)"
                    }
                    _state.value = if (occupied) {
                        current.copy(
                            macAddress = normalizedMac,
                            retryAfterMs = backoffRemaining,
                        )
                    } else {
                        ObdConnectionState(
                            status = ObdConnectionStatus.UNAVAILABLE,
                            macAddress = normalizedMac,
                            detail = reason,
                            issue = ObdConnectionIssue.BACKOFF,
                            retryAfterMs = backoffRemaining,
                        )
                    }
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
                    val nowMs = timeProvider.nowMillis()
                    val retryAfter = recordFailure(nowMs)
                    _state.value = failureState(error, normalizedMac, retryAfter, nowMs)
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
                    val nowMs = timeProvider.nowMillis()
                    val retryAfter = recordFailure(nowMs)
                    _state.value = failureState(wrapped, normalizedMac, retryAfter, nowMs)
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
                val nowMs = timeProvider.nowMillis()
                val retryAfter = recordFailure(nowMs)
                _state.value = failureState(error, normalizedMac, retryAfter, nowMs)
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
     * Cède le socket déjà ouvert à `OBD capture` si la session standard cible la
     * même MAC, sans fermer la connexion Bluetooth.
     */
    private suspend fun detachForCapture(macAddress: String): ObdTransport? =
        withContext(NonCancellable) {
            val normalizedMac = macAddress.trim().uppercase()
            mutex.withLock {
                val transport = activeTransport
                val session = activeSession
                val active = activeMac
                when {
                    transport == null || session == null -> null
                    !active.equals(normalizedMac, ignoreCase = true) -> {
                        closeActive()
                        _state.value = ObdConnectionState(ObdConnectionStatus.DISCONNECTED)
                        null
                    }
                    else -> {
                        activeTransport = null
                        activeSession = null
                        activeMac = null
                        resetFailureState()
                        _state.value = ObdConnectionState(ObdConnectionStatus.DISCONNECTED)
                        transport
                    }
                }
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

    private fun failureState(
        error: ObdTransportException,
        macAddress: String,
        retryAfterMs: Long,
        nowMillis: Long,
    ): ObdConnectionState {
        val circuitRemaining = circuitOpenUntilMillis - nowMillis
        if (circuitRemaining > 0) {
            return ObdConnectionState(
                status = ObdConnectionStatus.UNAVAILABLE,
                macAddress = macAddress,
                detail = "Circuit OBD ouvert après $consecutiveFailures échec(s) : " +
                    (error.message ?: "erreur inconnue"),
                issue = ObdConnectionIssue.CIRCUIT_OPEN,
                retryAfterMs = circuitRemaining,
            )
        }
        val occupied = error.failure == ObdTransportFailure.OCCUPIED
        return ObdConnectionState(
            status = if (occupied) ObdConnectionStatus.OCCUPIED else ObdConnectionStatus.UNAVAILABLE,
            macAddress = macAddress,
            detail = error.message,
            issue = error.failure.toIssue(),
            retryAfterMs = retryAfterMs,
        )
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

private fun ObdTransportFailure.toIssue(): ObdConnectionIssue = when (this) {
    ObdTransportFailure.PERMISSION_DENIED -> ObdConnectionIssue.PERMISSION_DENIED
    ObdTransportFailure.BLUETOOTH_DISABLED -> ObdConnectionIssue.BLUETOOTH_DISABLED
    ObdTransportFailure.DEVICE_NOT_FOUND -> ObdConnectionIssue.DEVICE_NOT_FOUND
    ObdTransportFailure.CONNECT_FAILED -> ObdConnectionIssue.CONNECT_FAILED
    ObdTransportFailure.OCCUPIED -> ObdConnectionIssue.OCCUPIED
    ObdTransportFailure.TIMEOUT -> ObdConnectionIssue.TIMEOUT
    ObdTransportFailure.IO_ERROR -> ObdConnectionIssue.IO_ERROR
    ObdTransportFailure.PROTOCOL_ERROR -> ObdConnectionIssue.PROTOCOL_ERROR
}
