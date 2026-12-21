package com.r5companion.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.r5companion.domain.model.ChargeLocation
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

@Entity(tableName = "charging_places")
data class ChargingPlaceEntity(
    @PrimaryKey val id: String,
    val name: String? = null,
    val latitude: Double,
    val longitude: Double,
    val locationType: ChargeLocation = ChargeLocation.EXTERIEUR,
    val createdAt: Instant = Clock.System.now(),
)
