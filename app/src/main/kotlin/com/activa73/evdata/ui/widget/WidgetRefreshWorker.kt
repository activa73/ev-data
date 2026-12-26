package com.activa73.evdata.ui.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.repository.TelemetryRepository

class WidgetRefreshWorker(
    context: Context,
    params: WorkerParameters,
    private val telemetryRepository: TelemetryRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching {
            telemetryRepository.snapshot(
                triggerChargeDetection = false,
                mode = TelemetryFetchMode.BATTERY_ONLY,
            )
        }
        return Result.success()
    }
}
