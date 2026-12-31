package com.activa73.evdata.data.telemetry.obd

import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Verrou d'accès exclusif au dongle SPP entre la télémétrie OBD standard et
 * le mode caché de capture. Seul point de coordination entre les deux modules :
 * le mode standard libère sa session avant que la capture ne prenne la main, et
 * ne peut plus se connecter tant que la capture est active.
 */
sealed interface ObdCaptureGrant {
    data class Granted(val existingTransport: ObdTransport?) : ObdCaptureGrant
    data object AlreadyActive : ObdCaptureGrant
}

@Singleton
class ObdDeviceAccess @Inject constructor() {
    private val activeFlag = AtomicBoolean(false)
    private val _captureActive = MutableStateFlow(false)
    val captureActive: StateFlow<Boolean> = _captureActive.asStateFlow()

    @Volatile
    private var releaseStandard: (suspend (String) -> ObdTransport?)? = null

    fun registerStandardReleaser(releaser: suspend (String) -> ObdTransport?) {
        releaseStandard = releaser
    }

    suspend fun beginCapture(macAddress: String): ObdCaptureGrant {
        if (!activeFlag.compareAndSet(false, true)) {
            return ObdCaptureGrant.AlreadyActive
        }
        _captureActive.value = true
        val existingTransport = runCatching {
            releaseStandard?.invoke(macAddress)
        }.getOrNull()
        return ObdCaptureGrant.Granted(existingTransport)
    }

    fun endCapture() {
        activeFlag.set(false)
        _captureActive.value = false
    }

    fun isCaptureActive(): Boolean = activeFlag.get()
}
