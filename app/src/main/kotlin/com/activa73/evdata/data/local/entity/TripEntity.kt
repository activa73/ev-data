package com.activa73.evdata.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

@Entity(
    tableName = "trips",
    indices = [Index("startTime"), Index("isSynced")],
)
data class TripEntity(
    @PrimaryKey val id: String,
    val vehicleProfileId: String,
    val vehicleProfileName: String,
    val batteryCapacityKwh: Double,
    val startTime: Instant,
    val endTime: Instant? = null,
    val distanceKm: Double = 0.0,
    val durationSec: Long = 0L,
    val avgSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val elevationGainM: Double = 0.0,
    val elevationLossM: Double = 0.0,
    val startBatteryPct: Int? = null,
    val endBatteryPct: Int? = null,
    val energyConsumedKwh: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val regeneratedKwh: Double = 0.0,
    val avgBatteryTemperatureC: Double? = null,
    val avgCabinTemperatureC: Double? = null,
    val consumptionKwh100Km: Double? = null,
    val estimatedCostEur: Double? = null,
    val ecoScore: Int? = null,
    val category: String = "PERSO",
    val isSynced: Boolean = false,
    val createdAt: Instant = Clock.System.now(),
    val driverLabel: String? = null,
    @ColumnInfo(defaultValue = "0") val updatedAt: Instant = createdAt,
    val deletedAt: Instant? = null,
    val duplicateOf: String? = null,
    val telemetrySource: String? = null,
)
