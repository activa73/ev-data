package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.usecase.TripDetectionDecision

interface TripAutoDetectionController {
    suspend fun evaluateCurrent(): TripDetectionDecision
}
