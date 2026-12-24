package com.activa73.evdata.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.activa73.evdata.domain.model.ChargeLocation
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

@Entity(
    tableName = "charges",
    indices = [Index("startTime"), Index("isSynced")],
)
data class ChargeEntity(
    @PrimaryKey val id: String,
    val vehicleProfileId: String,
    val vehicleProfileName: String,
    val batteryCapacityKwh: Double,
    val startTime: Instant,
    val endTime: Instant? = null,
    val locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val startBatteryPct: Int? = null,
    val endBatteryPct: Int? = null,
    val energyAddedKwh: Double? = null,
    val avgPowerKw: Double? = null,
    val costEur: Double? = null,
    val isSynced: Boolean = false,
    val createdAt: Instant = Clock.System.now(),
    val driverLabel: String? = null,
    @ColumnInfo(defaultValue = "0") val updatedAt: Instant = createdAt,
    val deletedAt: Instant? = null,
    val duplicateOf: String? = null,
)
