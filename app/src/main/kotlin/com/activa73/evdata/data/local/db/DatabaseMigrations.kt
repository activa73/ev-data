package com.activa73.evdata.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `charging_places` (" +
                "`id` TEXT NOT NULL, " +
                "`name` TEXT, " +
                "`latitude` REAL NOT NULL, " +
                "`longitude` REAL NOT NULL, " +
                "`locationType` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `trips` ADD COLUMN `regeneratedKwh` REAL NOT NULL DEFAULT 0",
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf("trips", "charges").forEach { table ->
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `driverLabel` TEXT")
            db.execSQL(
                "ALTER TABLE `$table` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `deletedAt` INTEGER")
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `duplicateOf` TEXT")
            db.execSQL("UPDATE `$table` SET `updatedAt` = `createdAt`")
        }
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `charge_samples` (" +
                "`chargeId` TEXT NOT NULL, " +
                "`timestamp` INTEGER NOT NULL, " +
                "`batteryPct` INTEGER, " +
                "`powerKw` REAL, " +
                "`isSynced` INTEGER NOT NULL, " +
                "PRIMARY KEY(`chargeId`, `timestamp`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_charge_samples_chargeId` " +
                "ON `charge_samples` (`chargeId`)",
        )
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `trips` ADD COLUMN `avgBatteryTemperatureC` REAL")
        db.execSQL("ALTER TABLE `trips` ADD COLUMN `avgCabinTemperatureC` REAL")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `trips` ADD COLUMN `telemetrySource` TEXT")
    }
}
