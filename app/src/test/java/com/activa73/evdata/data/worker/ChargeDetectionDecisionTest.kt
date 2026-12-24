package com.activa73.evdata.data.worker

import com.activa73.evdata.domain.model.ChargingStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class ChargeDetectionDecisionTest {

    @Test
    fun `charging without active charge starts a charge`() {
        assertEquals(
            ChargeDetectionAction.START,
            decideChargeDetection(ChargingStatus.CHARGING, hasActiveCharge = false),
        )
    }

    @Test
    fun `charging with active charge continues monitoring`() {
        assertEquals(
            ChargeDetectionAction.CONTINUE,
            decideChargeDetection(ChargingStatus.CHARGING, hasActiveCharge = true),
        )
    }

    @Test
    fun `idle or complete with active charge finalizes it`() {
        assertEquals(
            ChargeDetectionAction.FINALIZE,
            decideChargeDetection(ChargingStatus.IDLE, hasActiveCharge = true),
        )
        assertEquals(
            ChargeDetectionAction.FINALIZE,
            decideChargeDetection(ChargingStatus.COMPLETE, hasActiveCharge = true),
        )
    }

    @Test
    fun `unknown status never starts or finalizes a charge`() {
        assertEquals(
            ChargeDetectionAction.NONE,
            decideChargeDetection(ChargingStatus.UNKNOWN, hasActiveCharge = false),
        )
        assertEquals(
            ChargeDetectionAction.RETRY,
            decideChargeDetection(ChargingStatus.UNKNOWN, hasActiveCharge = true),
        )
    }

    @Test
    fun `idle or complete without active charge does nothing`() {
        assertEquals(
            ChargeDetectionAction.NONE,
            decideChargeDetection(ChargingStatus.IDLE, hasActiveCharge = false),
        )
        assertEquals(
            ChargeDetectionAction.NONE,
            decideChargeDetection(ChargingStatus.COMPLETE, hasActiveCharge = false),
        )
    }
}
