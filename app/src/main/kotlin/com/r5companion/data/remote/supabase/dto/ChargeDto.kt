package com.r5companion.data.remote.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChargeDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("vehicle_profile_name") val vehicleProfileName: String,
    @SerialName("battery_capacity_kwh") val batteryCapacityKwh: Double,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("location_name") val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("start_battery_pct") val startBatteryPct: Int? = null,
    @SerialName("end_battery_pct") val endBatteryPct: Int? = null,
    @SerialName("energy_added_kwh") val energyAddedKwh: Double? = null,
    @SerialName("avg_power_kw") val avgPowerKw: Double? = null,
    @SerialName("cost_eur") val costEur: Double? = null,
    @SerialName("created_at") val createdAt: String,
)
