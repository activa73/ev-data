package com.activa73.evdata.domain.model

enum class TripAutoStartFailureReason {
    LOCATION_DISABLED,
    LOCATION_PERMISSION,
    BACKGROUND_LOCATION_PERMISSION,
    BACKGROUND_RESTRICTED,
    SERVICE_START_REFUSED,
    SERVICE_FOREGROUND_REFUSED,
    UNKNOWN;

    companion object {
        fun fromStorage(value: String?): TripAutoStartFailureReason =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

data class TripAutoStartFailure(
    val reason: TripAutoStartFailureReason,
    val timestampMs: Long,
)
