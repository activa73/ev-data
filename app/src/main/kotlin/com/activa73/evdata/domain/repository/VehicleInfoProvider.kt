package com.activa73.evdata.domain.repository

data class VehicleInfo(
    val modelLabel: String? = null,
    val energyCode: String? = null,
    val rangeKm: Double? = null,
    val batteryPct: Int? = null,
    val vcd: String? = null,
)

interface VehicleInfoProvider {
    suspend fun fetchVehicleInfo(): VehicleInfo?
}
