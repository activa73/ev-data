package com.activa73.evdata.data.notifications

import com.activa73.evdata.domain.model.ChargingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartNotificationPolicyTest {

    @Test
    fun `soc target notifies only when target is reached`() {
        assertFalse(shouldNotifySocTarget(79, 80))
        assertTrue(shouldNotifySocTarget(80, 80))
        assertTrue(shouldNotifySocTarget(81, 80))
        assertFalse(shouldNotifySocTarget(null, 80))
        assertFalse(shouldNotifySocTarget(80, null))
    }

    @Test
    fun `low battery ignores charging and completion`() {
        assertTrue(shouldNotifyLowBattery(20, 20, ChargingStatus.IDLE))
        assertTrue(shouldNotifyLowBattery(15, 20, ChargingStatus.UNKNOWN))
        assertFalse(shouldNotifyLowBattery(21, 20, ChargingStatus.IDLE))
        assertFalse(shouldNotifyLowBattery(15, 20, ChargingStatus.CHARGING))
        assertFalse(shouldNotifyLowBattery(15, 20, ChargingStatus.COMPLETE))
        assertFalse(shouldNotifyLowBattery(null, 20, ChargingStatus.IDLE))
        assertFalse(shouldNotifyLowBattery(0, 20, ChargingStatus.IDLE))
        assertFalse(shouldNotifyLowBattery(-1, 20, ChargingStatus.IDLE))
    }

    @Test
    fun `battery percentage must be plausible`() {
        assertTrue(isPlausibleBatteryPct(1))
        assertTrue(isPlausibleBatteryPct(100))
        assertFalse(isPlausibleBatteryPct(0))
        assertFalse(isPlausibleBatteryPct(-5))
        assertFalse(isPlausibleBatteryPct(101))
        assertFalse(isPlausibleBatteryPct(null))
    }

    @Test
    fun `low battery alert resets on charge or hysteresis margin`() {
        assertTrue(shouldResetLowBatteryAlert(25, 20, ChargingStatus.IDLE))
        assertFalse(shouldResetLowBatteryAlert(24, 20, ChargingStatus.IDLE))
        assertTrue(shouldResetLowBatteryAlert(15, 20, ChargingStatus.CHARGING))
        assertTrue(shouldResetLowBatteryAlert(15, 20, ChargingStatus.COMPLETE))
        assertFalse(shouldResetLowBatteryAlert(null, 20, ChargingStatus.IDLE))
    }

    @Test
    fun `plug reminder time is due at or after configured time`() {
        assertFalse(isPlugReminderDue(20, 59, 21, 0))
        assertTrue(isPlugReminderDue(21, 0, 21, 0))
        assertTrue(isPlugReminderDue(23, 30, 21, 0))
    }

    @Test
    fun `home detection uses a 150 meter radius`() {
        assertTrue(isAtHome(48.8566, 2.3522, 48.8566, 2.3522))
        assertTrue(isAtHome(48.8569, 2.3522, 48.8566, 2.3522))
        assertFalse(isAtHome(48.86, 2.3522, 48.8566, 2.3522))
        assertFalse(isAtHome(null, 2.3522, 48.8566, 2.3522))
        assertFalse(isAtHome(48.8566, 2.3522, null, null))
        assertEquals(150.0, HOME_REMINDER_RADIUS_METERS, 0.0)
    }

    @Test
    fun `vehicle is considered plugged when charging complete or plug status is one`() {
        assertTrue(isVehicleAlreadyPlugged(ChargingStatus.CHARGING, null))
        assertTrue(isVehicleAlreadyPlugged(ChargingStatus.COMPLETE, 0))
        assertTrue(isVehicleAlreadyPlugged(ChargingStatus.IDLE, 1))
        assertFalse(isVehicleAlreadyPlugged(ChargingStatus.IDLE, 0))
        assertFalse(isVehicleAlreadyPlugged(ChargingStatus.IDLE, null))
    }
}
