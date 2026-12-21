package com.r5companion.domain.repository

import com.r5companion.domain.model.TelemetrySnapshot
import kotlinx.coroutines.flow.Flow

interface TelemetryRepository {
    fun observeSnapshot(): Flow<TelemetrySnapshot>
    suspend fun snapshot(): TelemetrySnapshot
}
