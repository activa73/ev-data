package com.activa73.evdata.data.telemetry.obd

import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Verrou d'accès exclusif au dongle SPP entre la télémétrie OBD standard et
 * le mode caché de capture. Seul point de coordination entre les deux modules :
 * le mode standard libère sa session avant que la capture ne prenne la main, et
 * ne peut plus se connecter tant que la capture est active.
 */
@Singleton
class ObdDeviceAccess @Inject constructor() {
    private val captureActive = AtomicBoolean(false)

    @Volatile
    private var releaseStandard: (suspend () -> Unit)? = null

    fun registerStandardReleaser(releaser: suspend () -> Unit) {
        releaseStandard = releaser
    }

    suspend fun beginCapture(): Boolean {
        if (!captureActive.compareAndSet(false, true)) return false
        runCatching { releaseStandard?.invoke() }
        return true
    }

    fun endCapture() {
        captureActive.set(false)
    }

    fun isCaptureActive(): Boolean = captureActive.get()
}
