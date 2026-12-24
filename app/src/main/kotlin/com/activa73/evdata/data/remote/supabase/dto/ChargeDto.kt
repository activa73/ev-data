package com.activa73.evdata.data.remote.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChargeDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("vehicle_profile_name") val vehicleProfileName: String,
    @SerialName("battery_capacity_kwh") val batteryCapacityKwh: Double,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String?,
    @SerialName("location_type") val locationType: String?,
    @SerialName("location_name") val locationName: String?,
    val latitude: Double?,
    val longitude: Double?,
    @SerialName("start_battery_pct") val startBatteryPct: Int?,
    @SerialName("end_battery_pct") val endBatteryPct: Int?,
    @SerialName("energy_added_kwh") val energyAddedKwh: Double?,
    @SerialName("avg_power_kw") val avgPowerKw: Double?,
    @SerialName("cost_eur") val costEur: Double?,
    @SerialName("created_at") val createdAt: String,
    @SerialName("driver_label") val driverLabel: String?,
    @SerialName("updated_at") val updatedAt: String?,
    @SerialName("deleted_at") val deletedAt: String?,
    @SerialName("duplicate_of") val duplicateOf: String?,
)
