package com.activa73.evdata.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.activa73.evdata.data.local.dao.ChargeDao
import com.activa73.evdata.data.local.dao.ChargeSampleDao
import com.activa73.evdata.data.local.dao.ChargingPlaceDao
import com.activa73.evdata.data.local.dao.TripDao
import com.activa73.evdata.data.local.dao.TripPointDao
import com.activa73.evdata.data.local.entity.ChargeEntity
import com.activa73.evdata.data.local.entity.ChargeSampleEntity
import com.activa73.evdata.data.local.entity.ChargingPlaceEntity
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.local.entity.TripPointEntity

@Database(
    entities = [
        TripEntity::class,
        TripPointEntity::class,
        ChargeEntity::class,
        ChargingPlaceEntity::class,
        ChargeSampleEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun tripPointDao(): TripPointDao
    abstract fun chargeDao(): ChargeDao
    abstract fun chargingPlaceDao(): ChargingPlaceDao
    abstract fun chargeSampleDao(): ChargeSampleDao
}
