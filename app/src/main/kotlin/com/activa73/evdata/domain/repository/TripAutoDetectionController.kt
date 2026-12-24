package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.usecase.TripDetectionDecision

interface TripAutoDetectionController {
    suspend fun evaluate(snapshot: TelemetrySnapshot): TripDetectionDecision
    suspend fun evaluateCurrent(): TripDetectionDecision
}
