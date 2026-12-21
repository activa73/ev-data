package com.r5companion.domain.repository

data class VehicleInfo(
    val modelLabel: String? = null,
    val energyCode: String? = null,
    val rangeKm: Double? = null,
    val batteryPct: Int? = null,
)

interface VehicleInfoProvider {
    suspend fun fetchVehicleInfo(): VehicleInfo?
}
