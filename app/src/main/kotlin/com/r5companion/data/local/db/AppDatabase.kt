package com.r5companion.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.r5companion.data.local.dao.ChargeDao
import com.r5companion.data.local.dao.ChargingPlaceDao
import com.r5companion.data.local.dao.TripDao
import com.r5companion.data.local.dao.TripPointDao
import com.r5companion.data.local.entity.ChargeEntity
import com.r5companion.data.local.entity.ChargingPlaceEntity
import com.r5companion.data.local.entity.TripEntity
import com.r5companion.data.local.entity.TripPointEntity

@Database(
    entities = [
        TripEntity::class,
        TripPointEntity::class,
        ChargeEntity::class,
        ChargingPlaceEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun tripPointDao(): TripPointDao
    abstract fun chargeDao(): ChargeDao
    abstract fun chargingPlaceDao(): ChargingPlaceDao
}
