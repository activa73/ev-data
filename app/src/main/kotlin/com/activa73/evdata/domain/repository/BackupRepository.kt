package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.BackupExport
import com.activa73.evdata.domain.model.BackupOverview
import com.activa73.evdata.domain.model.RestoreMode
import com.activa73.evdata.domain.model.RestoreResult

interface BackupRepository {
    suspend fun exportBackup(): BackupExport
    suspend fun inspectBackup(json: String): BackupOverview
    suspend fun restoreBackup(json: String, mode: RestoreMode): RestoreResult
}
