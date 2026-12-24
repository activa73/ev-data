package com.activa73.evdata.data.remote.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TripDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("vehicle_profile_name") val vehicleProfileName: String,
    @SerialName("battery_capacity_kwh") val batteryCapacityKwh: Double,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String?,
    @SerialName("start_address") val startAddress: String?,
    @SerialName("end_address") val endAddress: String?,
    @SerialName("distance_km") val distanceKm: Double?,
    @SerialName("duration_sec") val durationSec: Long?,
    @SerialName("avg_speed_kmh") val avgSpeedKmh: Double?,
    @SerialName("max_speed_kmh") val maxSpeedKmh: Double?,
    @SerialName("elevation_gain_m") val elevationGainM: Double?,
    @SerialName("elevation_loss_m") val elevationLossM: Double?,
    @SerialName("start_battery_pct") val startBatteryPct: Int?,
    @SerialName("end_battery_pct") val endBatteryPct: Int?,
    @SerialName("energy_consumed_kwh") val energyConsumedKwh: Double?,
    @SerialName("regenerated_kwh") val regeneratedKwh: Double?,
    @SerialName("consumption_kwh_100km") val consumptionKwh100Km: Double?,
    @SerialName("estimated_cost_eur") val estimatedCostEur: Double?,
    @SerialName("eco_score") val ecoScore: Int?,
    val category: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("driver_label") val driverLabel: String?,
    @SerialName("updated_at") val updatedAt: String?,
    @SerialName("deleted_at") val deletedAt: String?,
    @SerialName("duplicate_of") val duplicateOf: String?,
)
