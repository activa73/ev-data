package com.activa73.evdata.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.activa73.evdata.domain.repository.SyncRepository

class SyncWorker(
    context: Context,
    params: WorkerParameters,
    private val syncRepository: SyncRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result =
        syncRepository.syncUnsynced().fold(
            onSuccess = { androidx.work.ListenableWorker.Result.success() },
            onFailure = { androidx.work.ListenableWorker.Result.retry() },
        )
}
