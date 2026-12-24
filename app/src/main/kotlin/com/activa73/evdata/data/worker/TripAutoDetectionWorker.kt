package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.activa73.evdata.domain.repository.TripAutoDetectionController

class TripAutoDetectionWorker(
    context: Context,
    params: WorkerParameters,
    private val autoDetectionController: TripAutoDetectionController,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result =
        runCatching { autoDetectionController.evaluateCurrent() }.fold(
            onSuccess = { androidx.work.ListenableWorker.Result.success() },
            onFailure = { androidx.work.ListenableWorker.Result.retry() },
        )
}
