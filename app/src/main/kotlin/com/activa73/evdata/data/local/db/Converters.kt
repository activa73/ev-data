package com.activa73.evdata.data.local.db

import androidx.room.TypeConverter
import com.activa73.evdata.domain.model.ChargeLocation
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
