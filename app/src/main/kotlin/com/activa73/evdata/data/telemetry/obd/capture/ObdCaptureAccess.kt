package com.activa73.evdata.data.telemetry.obd.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Déverrouillage en mémoire uniquement : jamais persisté, reverrouillé en quittant. */
@Singleton
class ObdCaptureAccess @Inject constructor() {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    fun unlock(code: String): Boolean {
        if (!ObdCapturePin.verify(code)) return false
        _unlocked.value = true
        return true
    }

    fun lock() {
        _unlocked.value = false
    }
}
