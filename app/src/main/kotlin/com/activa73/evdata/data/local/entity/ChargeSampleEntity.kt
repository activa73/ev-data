package com.activa73.evdata.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import kotlinx.datetime.Instant

@Entity(
    tableName = "charge_samples",
    primaryKeys = ["chargeId", "timestamp"],
    indices = [Index("chargeId")],
)
data class ChargeSampleEntity(
    val chargeId: String,
    val timestamp: Instant,
    val batteryPct: Int? = null,
    val powerKw: Double? = null,
    val isSynced: Boolean = false,
)
