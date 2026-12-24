package com.activa73.evdata.data.remote.supabase.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TripRouteDto(
    @SerialName("trip_id") val tripId: String,
    @SerialName("user_id") val userId: String,
    val points: List<RoutePointDto>,
)
