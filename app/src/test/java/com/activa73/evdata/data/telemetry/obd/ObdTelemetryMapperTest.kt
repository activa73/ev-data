package com.activa73.evdata.data.telemetry.obd

import com.activa73.evdata.domain.model.ChargingStatus
import com.activa73.evdata.domain.model.ObdPlugType
import com.activa73.evdata.domain.model.ObdTelemetry
import com.activa73.evdata.domain.model.ObdWakeState
import com.activa73.evdata.domain.model.TelemetrySource
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ObdTelemetryMapperTest {

    private val timestamp = Instant.fromEpochSeconds(1_700_000_000)

    private fun did(ecu: ObdEcu, did: Int) = ObdDid(ecu, did)

    private fun values(vararg pairs: Pair<ObdDid, Double>): Map<ObdDid, Double> =
        mapOf(*pairs)

    @Test
    fun `loi de soc affiche arrondie et plafonnee`() {
        assertEquals(0, ObdTelemetryMapper.displaySocPct(0.0))
        assertEquals(0, ObdTelemetryMapper.displaySocPct(3.45))
        assertEquals(1, ObdTelemetryMapper.displaySocPct(4.39))
        assertEquals(50, ObdTelemetryMapper.displaySocPct(50.0))
        assertEquals(81, ObdTelemetryMapper.displaySocPct(80.0))
        assertEquals(100, ObdTelemetryMapper.displaySocPct(100.0))
        assertEquals(100, ObdTelemetryMapper.displaySocPct(120.0))
    }

    @Test
    fun `mapping complet vehicule pret en charge`() {
        val mapped = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 3.0,
                did(ObdEcu.DA, 0x01F0) to 0.0,
                did(ObdEcu.DA, 0x3050) to 1.0,
                did(ObdEcu.DA, 0x305A) to 1.0,
                did(ObdEcu.DA, 0xF4B3) to 11.2,
                did(ObdEcu.DA, 0xF4A6) to 12345.6,
                did(ObdEcu.TWO_D, 0x4B04) to 5.0,
                did(ObdEcu.DB, 0x9002) to 80.0,
                did(ObdEcu.DB, 0x9001) to 77.0,
                did(ObdEcu.DB, 0x9005) to 400.0,
                did(ObdEcu.DB, 0x9284) to -32.0,
                did(ObdEcu.DB, 0x9007) to 3.2,
                did(ObdEcu.DB, 0x9009) to 3.1,
                did(ObdEcu.DB, 0x9012) to 20.0,
                did(ObdEcu.DB, 0x9013) to 19.0,
                did(ObdEcu.DB, 0x9014) to 21.0,
                did(ObdEcu.DB, 0x91CD) to 18.0,
                did(ObdEcu.DB, 0x9011) to 13.5,
                did(ObdEcu.DB, 0x91C8) to 52.0,
                did(ObdEcu.DB, 0x9018) to 110.0,
                did(ObdEcu.DB, 0x925F) to 12345.5,
                did(ObdEcu.DD, 0x3004) to 14.2,
                did(ObdEcu.DD, 0x3013) to 300.0,
                did(ObdEcu.DD, 0x3022) to 35.0,
                did(ObdEcu.DD, 0x5000) to 230.0,
            ),
        )

        assertEquals(timestamp, mapped.updatedAt)
        assertEquals(ObdWakeState.READY, mapped.wakeState)
        assertEquals(80.0, mapped.socUserPct!!, 1e-9)
        assertEquals(77.0, mapped.socRealPct!!, 1e-9)
        assertEquals(81, mapped.socDisplayPct)
        assertEquals(400.0, mapped.packVoltageV!!, 1e-9)
        assertEquals(-32.0, mapped.packCurrentA!!, 1e-9)
        assertEquals(-12.8, mapped.packPowerKw!!, 1e-9)
        assertEquals(3.1, mapped.cellMinV!!, 1e-9)
        assertEquals(3.2, mapped.cellMaxV!!, 1e-9)
        assertEquals(0.1, mapped.cellDeltaV!!, 1e-9)
        assertEquals(20.0, mapped.batteryAvgTempC!!, 1e-9)
        assertEquals(19.0, mapped.batteryMinTempC!!, 1e-9)
        assertEquals(21.0, mapped.batteryMaxTempC!!, 1e-9)
        assertEquals(18.0, mapped.coolantTempC!!, 1e-9)
        assertEquals(13.5, mapped.twelveVoltV!!, 1e-9)
        assertEquals(52.0, mapped.availableEnergyKwh!!, 1e-9)
        assertEquals(110.0, mapped.maxChargePowerKw!!, 1e-9)
        assertEquals(true, mapped.charging)
        assertEquals(ObdPlugType.AC, mapped.plugType)
        // F4B3 (11,2 kW) est préféré à la puissance calculée tension x courant (12,8 kW).
        assertEquals(11.2, mapped.chargingPowerKw!!, 1e-9)
        assertEquals(14.2, mapped.dcDcOutputV!!, 1e-9)
        assertEquals(300.0, mapped.dcDcPowerW!!, 1e-9)
        assertEquals(35.0, mapped.chargerTempC!!, 1e-9)
        assertEquals(230.0, mapped.acSupplyVoltageV!!, 1e-9)
        // En charge, la vitesse 2D est ignorée ; seule 01F0 du superviseur est utilisée.
        assertEquals(0.0, mapped.speedKmh!!, 1e-9)
        // Odomètre : source superviseur DA F4A6.
        assertEquals(12345.6, mapped.odometerKm!!, 1e-9)
    }

    @Test
    fun `puissance de charge calculee si F4B3 absent`() {
        val charging = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 1.0,
                did(ObdEcu.DA, 0x3050) to 1.0,
                did(ObdEcu.DB, 0x9005) to 400.0,
                did(ObdEcu.DB, 0x9284) to -32.0,
            ),
        )
        assertEquals(true, charging.charging)
        assertEquals(12.8, charging.chargingPowerKw!!, 1e-9)

        val idle = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 1.0,
                did(ObdEcu.DA, 0x3050) to 0.0,
                did(ObdEcu.DB, 0x9005) to 400.0,
                did(ObdEcu.DB, 0x9284) to 50.0,
            ),
        )
        assertEquals(false, idle.charging)
        assertEquals(20.0, idle.packPowerKw!!, 1e-9)
        assertNull(idle.chargingPowerKw)
    }

    @Test
    fun `superviseur endormi neutralise conduite mais garde la charge`() {
        val asleepIdle = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 0.0,
                did(ObdEcu.DA, 0x01F0) to 99.0,
                did(ObdEcu.DA, 0xF4A6) to 999.0,
                did(ObdEcu.DA, 0x3050) to 0.0,
                did(ObdEcu.DA, 0x305A) to 2.0,
                did(ObdEcu.DA, 0xF4B3) to 0.0,
                did(ObdEcu.TWO_D, 0x4B04) to 12.34,
                did(ObdEcu.DB, 0x9005) to 400.0,
                did(ObdEcu.DB, 0x9284) to 0.0,
                did(ObdEcu.DB, 0x925F) to 12345.5,
            ),
        )
        assertEquals(ObdWakeState.ASLEEP, asleepIdle.wakeState)
        assertNull(asleepIdle.speedKmh)
        assertNull(asleepIdle.odometerKm)
        assertEquals(false, asleepIdle.charging)
        assertEquals(ObdPlugType.DC, asleepIdle.plugType)
        assertEquals(0.0, asleepIdle.chargingPowerKw!!, 1e-9)

        val asleepCharging = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 0.0,
                did(ObdEcu.DA, 0x01F0) to 99.0,
                did(ObdEcu.DA, 0x3050) to 1.0,
                did(ObdEcu.DA, 0x305A) to 2.0,
                did(ObdEcu.DA, 0xF4B3) to 50.0,
                did(ObdEcu.TWO_D, 0x4B04) to 55.0,
                did(ObdEcu.DB, 0x9005) to 400.0,
                did(ObdEcu.DB, 0x9284) to -120.0,
                did(ObdEcu.DB, 0x925F) to 12345.5,
            ),
        )
        assertEquals(true, asleepCharging.charging)
        assertEquals(ObdPlugType.DC, asleepCharging.plugType)
        assertEquals(50.0, asleepCharging.chargingPowerKw!!, 1e-9)
        // En charge, même endormi, la vitesse et l'odomètre superviseur sont neutralisés.
        assertNull(asleepCharging.speedKmh)
        assertNull(asleepCharging.odometerKm)

        val chargingWithoutBmsOdo = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 0.0,
                did(ObdEcu.DA, 0xF4A6) to 999.0,
            ),
        )
        assertNull(chargingWithoutBmsOdo.odometerKm)
    }

    @Test
    fun `etat de reveil inconnu neutralise tous les etats superviseur`() {
        val mapped = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x01F0) to 50.0,
                did(ObdEcu.DA, 0x3050) to 1.0,
                did(ObdEcu.DA, 0x305A) to 1.0,
                did(ObdEcu.DA, 0xF4B3) to 11.0,
                did(ObdEcu.DA, 0xF4A6) to 1000.0,
                did(ObdEcu.DB, 0x9002) to 50.0,
                did(ObdEcu.DB, 0x9005) to 400.0,
            ),
        )
        assertEquals(ObdWakeState.UNKNOWN, mapped.wakeState)
        assertNull(mapped.charging)
        assertNull(mapped.plugType)
        assertNull(mapped.chargingPowerKw)
        assertNull(mapped.speedKmh)
        assertNull(mapped.odometerKm)
        assertEquals(50.0, mapped.socUserPct!!, 1e-9)
        assertEquals(50, mapped.socDisplayPct)
        assertEquals(400.0, mapped.packVoltageV!!, 1e-9)
    }

    @Test
    fun `valeurs invalides et champs absents restent nuls`() {
        val unknownWake = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 2.0,
                did(ObdEcu.DA, 0x3050) to 2.0,
                did(ObdEcu.DA, 0x305A) to 9.0,
            ),
        )
        assertEquals(ObdWakeState.UNKNOWN, unknownWake.wakeState)
        assertNull(unknownWake.charging)
        assertNull(unknownWake.plugType)
        assertNull(unknownWake.socUserPct)
        assertNull(unknownWake.socDisplayPct)
        assertNull(unknownWake.packVoltageV)
        assertNull(unknownWake.packPowerKw)
        assertNull(unknownWake.cellDeltaV)
        assertNull(unknownWake.chargingPowerKw)
        assertNull(unknownWake.speedKmh)
        assertNull(unknownWake.odometerKm)

        val invalidWithKnownWake = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 1.0,
                did(ObdEcu.DA, 0x3050) to 2.0,
                did(ObdEcu.DA, 0x305A) to 9.0,
            ),
        )
        assertEquals(ObdWakeState.AWAKE, invalidWithKnownWake.wakeState)
        assertNull(invalidWithKnownWake.charging)
        assertEquals(ObdPlugType.UNKNOWN, invalidWithKnownWake.plugType)
    }

    @Test
    fun `un soc utilisateur nul ou aberrant est ignore`() {
        val zero = ObdTelemetryMapper.map(
            timestamp,
            values(
                did(ObdEcu.DA, 0x012C) to 0.0,
                did(ObdEcu.DB, 0x9002) to 0.0,
            ),
        )
        assertNull(zero.socUserPct)
        assertNull(zero.socDisplayPct)
        assertNull(ObdTelemetryMapper.toSnapshot(zero).batteryPct)

        val over = ObdTelemetryMapper.map(
            timestamp,
            values(did(ObdEcu.DB, 0x9002) to 120.0),
        )
        assertNull(over.socUserPct)
        assertNull(over.socDisplayPct)
    }

    @Test
    fun `conversion en snapshot with provenance obd`() {
        val obd = ObdTelemetry(
            updatedAt = timestamp,
            wakeState = ObdWakeState.AWAKE,
            socUserPct = 80.0,
            socDisplayPct = 81,
            charging = true,
            chargingPowerKw = 11.2,
            speedKmh = 0.0,
            odometerKm = 12345.5,
        )
        val snapshot = ObdTelemetryMapper.toSnapshot(obd)
        assertEquals(timestamp, snapshot.timestamp)
        assertEquals(81, snapshot.batteryPct)
        assertEquals(12345.5, snapshot.odometerKm!!, 1e-9)
        assertEquals(0.0, snapshot.speedKmh!!, 1e-9)
        assertEquals(ChargingStatus.CHARGING, snapshot.chargingStatus)
        assertEquals(11.2, snapshot.chargingPowerKw!!, 1e-9)
        assertEquals(TelemetrySource.OBD, snapshot.source)
        assertSame(obd, snapshot.obd)
        assertNull(snapshot.rangeKm)
        assertNull(snapshot.latitude)
        assertNull(snapshot.longitude)
        assertNotNull(snapshot.obd)
        val battery = snapshot.details?.battery
        assertNotNull(battery)
        requireNotNull(battery)
        assertEquals(81, battery.levelPct)
        assertEquals(11.2, battery.chargingPowerKw!!, 1e-9)
        assertNull(battery.temperatureC)
        assertNull(battery.plugStatus)

        assertEquals(
            ChargingStatus.IDLE,
            ObdTelemetryMapper.toSnapshot(obd.copy(charging = false)).chargingStatus,
        )
        assertEquals(
            ChargingStatus.UNKNOWN,
            ObdTelemetryMapper.toSnapshot(obd.copy(charging = null)).chargingStatus,
        )

        val empty = ObdTelemetryMapper.toSnapshot(ObdTelemetry(updatedAt = timestamp))
        assertNull(empty.batteryPct)
        assertNull(empty.odometerKm)
        assertNull(empty.speedKmh)
        assertNull(empty.chargingPowerKw)
        assertEquals(ChargingStatus.UNKNOWN, empty.chargingStatus)
        assertNull(empty.details)
    }

    @Test
    fun `conversion en snapshot mappe la batterie et la prise`() {
        val base = ObdTelemetry(
            updatedAt = timestamp,
            batteryAvgTempC = 18.5,
            availableEnergyKwh = 32.4,
            plugType = ObdPlugType.AC,
        )
        val ac = ObdTelemetryMapper.toSnapshot(base).details!!.battery!!
        assertEquals(18.5, ac.temperatureC!!, 1e-9)
        assertEquals(32.4, ac.availableEnergyKwh!!, 1e-9)
        assertEquals(1, ac.plugStatus)
        assertEquals(ObdPlugType.AC, ac.plugType)
        assertEquals(timestamp, ac.updatedAt)

        assertEquals(
            0,
            ObdTelemetryMapper.toSnapshot(base.copy(plugType = ObdPlugType.NONE))
                .details!!.battery!!.plugStatus,
        )
        assertEquals(
            1,
            ObdTelemetryMapper.toSnapshot(base.copy(plugType = ObdPlugType.DC))
                .details!!.battery!!.plugStatus,
        )
        assertNull(
            ObdTelemetryMapper.toSnapshot(base.copy(plugType = ObdPlugType.UNKNOWN))
                .details!!.battery!!.plugStatus,
        )
        assertNull(
            ObdTelemetryMapper.toSnapshot(
                base.copy(batteryAvgTempC = null, batteryMaxTempC = 22.0),
            ).details!!.battery!!.temperatureC,
        )
    }

    @Test
    fun `temps restant de charge estime a partir de la capacite et de la puissance`() {
        val obd = ObdTelemetry(
            updatedAt = timestamp,
            charging = true,
            socDisplayPct = 80,
            chargingPowerKw = 10.0,
            plugType = ObdPlugType.DC,
        )

        val estimated = ObdTelemetryMapper.toSnapshot(obd, batteryCapacityKwh = 50.0)
            .details!!.battery!!
        assertEquals(60, estimated.chargingRemainingTimeMin)
        assertEquals(true, estimated.chargingRemainingTimeEstimated)

        val withoutCapacity = ObdTelemetryMapper.toSnapshot(obd)
            .details!!.battery!!
        assertNull(withoutCapacity.chargingRemainingTimeMin)
        assertEquals(false, withoutCapacity.chargingRemainingTimeEstimated)

        val notCharging = ObdTelemetryMapper.toSnapshot(
            obd.copy(charging = false),
            batteryCapacityKwh = 50.0,
        ).details!!.battery!!
        assertNull(notCharging.chargingRemainingTimeMin)
    }
}
