package com.r5companion.data.telemetry

import com.r5companion.data.telemetry.kamereon.KamereonTelemetryProvider
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.VehicleInfo
import com.r5companion.domain.repository.VehicleInfoProvider
import javax.inject.Inject
import javax.inject.Singleton

/** Ne renvoie des infos que si la télémétrie réelle Kamereon est active (pas en Mock). */
@Singleton
class VehicleInfoProviderImpl @Inject constructor(
    private val kamereonTelemetryProvider: KamereonTelemetryProvider,
    private val telemetryRepository: TelemetryRepository,
) : VehicleInfoProvider {

    override suspend fun fetchVehicleInfo(): VehicleInfo? {
        val snapshot = runCatching { telemetryRepository.snapshot() }.getOrNull() ?: return null
        if (snapshot.source != TelemetrySource.KAMEREON) return null

        val details = runCatching { kamereonTelemetryProvider.fetchVehicleDetails() }.getOrNull()
        return VehicleInfo(
            modelLabel = details?.model?.label,
            energyCode = details?.energy?.code ?: details?.engineEnergyType,
            rangeKm = snapshot.rangeKm,
            batteryPct = snapshot.batteryPct,
            vcd = details?.vcd,
        )
    }
}
