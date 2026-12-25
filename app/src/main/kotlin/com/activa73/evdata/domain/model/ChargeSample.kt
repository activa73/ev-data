package com.activa73.evdata.domain.model

import kotlinx.datetime.Instant

/** Point de mesure du niveau de charge pendant une recharge. */
data class ChargeSample(
    val chargeId: String,
    val timestamp: Instant,
    val batteryPct: Int? = null,
    val powerKw: Double? = null,
)
