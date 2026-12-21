package com.r5companion.data.local.db

import androidx.room.TypeConverter
import com.r5companion.domain.model.ChargeLocation
import kotlinx.datetime.Instant

class Converters {
    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilliseconds()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? =
        value?.let { Instant.fromEpochMilliseconds(it) }

    @TypeConverter
    fun chargeLocationToName(value: ChargeLocation?): String? = value?.name

    @TypeConverter
    fun nameToChargeLocation(value: String?): ChargeLocation? =
        value?.let { runCatching { ChargeLocation.valueOf(it) }.getOrNull() }
}
