package com.r5companion.data.repository

import com.r5companion.data.telemetry.TelemetryProvider
import com.r5companion.data.worker.ChargeDetectionScheduler
import com.r5companion.domain.model.TelemetryFetchMode
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.repository.TelemetryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import javax.inject.Inject
import javax.inject.Named

class TelemetryRepositoryImpl @Inject constructor(
    @Named("active") private val provider: TelemetryProvider,
    private val chargeDetectionScheduler: ChargeDetectionScheduler,
) : TelemetryRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sharedSnapshots = provider.observeTelemetry()
        .onEach { snapshot -> chargeDetectionScheduler.onSnapshot(snapshot) }
        .shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            replay = 1,
        )

    override fun observeSnapshot(): Flow<TelemetrySnapshot> = sharedSnapshots

    override suspend fun snapshot(
        triggerChargeDetection: Boolean,
        mode: TelemetryFetchMode,
    ): TelemetrySnapshot =
        provider.currentTelemetry(mode).also { snapshot ->
            if (triggerChargeDetection) chargeDetectionScheduler.onSnapshot(snapshot)
        }
}
