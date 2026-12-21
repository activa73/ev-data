package com.r5companion.data.repository

import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.data.telemetry.TelemetryProvider
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Named

class TelemetryRepositoryImpl @Inject constructor(
    @Named("active") private val provider: TelemetryProvider,
) : TelemetryRepository {

    override fun observeSnapshot(): Flow<TelemetrySnapshot> = provider.observeTelemetry()

    override suspend fun snapshot(): TelemetrySnapshot = provider.currentTelemetry()
}
