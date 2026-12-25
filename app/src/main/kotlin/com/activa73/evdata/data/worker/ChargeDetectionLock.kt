package com.activa73.evdata.data.worker

import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

/** Sérialise la détection de recharge pour éviter deux créations simultanées locales. */
@Singleton
class ChargeDetectionLock @Inject constructor() {
    val mutex = Mutex()
}
