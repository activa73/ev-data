package com.r5companion.data.remote.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TripDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("vehicle_profile_name") val vehicleProfileName: String,
    @SerialName("battery_capacity_kwh") val batteryCapacityKwh: Double,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String? = null,
    @SerialName("start_address") val startAddress: String? = null,
    @SerialName("end_address") val endAddress: String? = null,
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("duration_sec") val durationSec: Long? = null,
    @SerialName("avg_speed_kmh") val avgSpeedKmh: Double? = null,
    @SerialName("max_speed_kmh") val maxSpeedKmh: Double? = null,
    @SerialName("elevation_gain_m") val elevationGainM: Double? = null,
    @SerialName("elevation_loss_m") val elevationLossM: Double? = null,
    @SerialName("start_battery_pct") val startBatteryPct: Int? = null,
    @SerialName("end_battery_pct") val endBatteryPct: Int? = null,
    @SerialName("energy_consumed_kwh") val energyConsumedKwh: Double? = null,
    @SerialName("regenerated_kwh") val regeneratedKwh: Double? = null,
    @SerialName("consumption_kwh_100km") val consumptionKwh100Km: Double? = null,
    @SerialName("estimated_cost_eur") val estimatedCostEur: Double? = null,
    val ecoScore: Int? = null,
    val category: String = "PERSO",
    @SerialName("created_at") val createdAt: String,
)
