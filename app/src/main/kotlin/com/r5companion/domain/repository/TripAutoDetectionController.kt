package com.r5companion.domain.repository

import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.usecase.TripDetectionDecision

interface TripAutoDetectionController {
    suspend fun evaluate(snapshot: TelemetrySnapshot): TripDetectionDecision
    suspend fun evaluateCurrent(): TripDetectionDecision
}
