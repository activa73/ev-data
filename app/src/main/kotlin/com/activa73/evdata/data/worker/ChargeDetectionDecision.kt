package com.activa73.evdata.data.worker

import com.activa73.evdata.domain.model.ChargingStatus

internal enum class ChargeDetectionAction {
    START,
    CONTINUE,
    FINALIZE,
    RETRY,
    NONE,
}

/** Décide l'action à mener à partir du statut Kamereon et de la charge active locale. */
internal fun decideChargeDetection(
    status: ChargingStatus,
    hasActiveCharge: Boolean,
): ChargeDetectionAction = when (status) {
    ChargingStatus.CHARGING -> if (hasActiveCharge) {
        ChargeDetectionAction.CONTINUE
    } else {
        ChargeDetectionAction.START
    }
    ChargingStatus.IDLE, ChargingStatus.COMPLETE -> if (hasActiveCharge) {
        ChargeDetectionAction.FINALIZE
    } else {
        ChargeDetectionAction.NONE
    }
    ChargingStatus.UNKNOWN -> if (hasActiveCharge) {
        ChargeDetectionAction.RETRY
    } else {
        ChargeDetectionAction.NONE
    }
}
