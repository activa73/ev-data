package com.activa73.evdata

import android.app.Application
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.activa73.evdata.data.trip.TripStateReconciler
import com.activa73.evdata.data.worker.ChargeDetectionWorker
import com.activa73.evdata.data.worker.R5WorkerFactory
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.data.worker.SyncWorker
import com.activa73.evdata.data.worker.TripAutoDetectionWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.WellKnownTileServer
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class EvDataApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: R5WorkerFactory
    @Inject lateinit var tripStateReconciler: TripStateReconciler

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this, "", WellKnownTileServer.MapLibre)
        scheduleWorkers()
        appScope.launch {
            runCatching { tripStateReconciler.reconcile() }
        }
    }

    private fun scheduleWorkers() {
        val workManager = WorkManager.getInstance(this)

        val chargeDetection = PeriodicWorkRequestBuilder<ChargeDetectionWorker>(
            15,
            TimeUnit.MINUTES,
        ).build()
        workManager.enqueueUniquePeriodicWork(
            "charge_detection",
            ExistingPeriodicWorkPolicy.KEEP,
            chargeDetection,
        )

        val tripAutoDetection = PeriodicWorkRequestBuilder<TripAutoDetectionWorker>(
            15,
            TimeUnit.MINUTES,
        ).build()
        workManager.enqueueUniquePeriodicWork(
            "trip_auto_detection",
            ExistingPeriodicWorkPolicy.KEEP,
            tripAutoDetection,
        )

        val sync = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        workManager.enqueueUniquePeriodicWork(
            "supabase_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            sync,
        )

        SyncScheduling.requestImmediate(this)
    }
}
