package com.activa73.evdata.data.remote.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChargeSampleDto(
    @SerialName("charge_id") val chargeId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("sampled_at") val sampledAt: String,
    @SerialName("battery_pct") val batteryPct: Int?,
    @SerialName("power_kw") val powerKw: Double?,
)
