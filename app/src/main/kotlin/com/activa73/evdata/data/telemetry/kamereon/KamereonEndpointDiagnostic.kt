package com.activa73.evdata.data.telemetry.kamereon

data class KamereonEndpointDiagnostic(
    val name: String,
    val url: String,
    val status: Int?,
    val body: String?,
    val error: String?,
)
