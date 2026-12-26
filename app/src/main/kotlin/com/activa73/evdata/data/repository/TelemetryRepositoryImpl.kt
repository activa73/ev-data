package com.activa73.evdata.data.repository

import android.content.Context
import com.activa73.evdata.data.notifications.SmartNotificationManager
import com.activa73.evdata.data.telemetry.TelemetryProvider
import com.activa73.evdata.data.widget.WidgetSnapshotStore
import com.activa73.evdata.data.worker.ChargeDetectionScheduler
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.ui.widget.WidgetUpdateScheduling
import dagger.hilt.android.qualifiers.ApplicationContext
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
    private val widgetSnapshotStore: WidgetSnapshotStore,
    private val smartNotificationManager: SmartNotificationManager,
    @ApplicationContext private val appContext: Context,
) : TelemetryRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sharedSnapshots = provider.observeTelemetry()
        .onEach { snapshot ->
            chargeDetectionScheduler.onSnapshot(snapshot)
            publishToWidget(snapshot)
        }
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
            publishToWidget(snapshot)
        }

    private fun publishToWidget(snapshot: TelemetrySnapshot) {
        widgetSnapshotStore.save(snapshot)
        WidgetUpdateScheduling.requestUpdate(appContext)
        smartNotificationManager.onTelemetrySnapshot(snapshot)
    }
}
