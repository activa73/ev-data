package com.r5companion.core.di

import android.content.Context
import androidx.room.Room
import com.r5companion.data.datastore.SettingsDataStore
import com.r5companion.data.export.AndroidCsvFileWriter
import com.r5companion.data.local.dao.ChargeDao
import com.r5companion.data.local.dao.ChargingPlaceDao
import com.r5companion.data.local.dao.TripDao
import com.r5companion.data.local.dao.TripPointDao
import com.r5companion.data.local.db.AppDatabase
import com.r5companion.data.local.db.MIGRATION_1_2
import com.r5companion.data.local.db.MIGRATION_2_3
import com.r5companion.data.local.db.MIGRATION_3_4
import com.r5companion.data.repository.ChargeRepositoryImpl
import com.r5companion.data.repository.ChargingPlaceRepositoryImpl
import com.r5companion.data.repository.CloudAccountRepositoryImpl
import com.r5companion.data.repository.RenaultCredentialsRepositoryImpl
import com.r5companion.data.repository.SettingsRepositoryImpl
import com.r5companion.data.repository.SyncRepositoryImpl
import com.r5companion.data.repository.TelemetryRepositoryImpl
import com.r5companion.data.repository.TripRepositoryImpl
import com.r5companion.data.telemetry.ActiveTelemetryProvider
import com.r5companion.data.telemetry.MockTelemetryProvider
import com.r5companion.data.telemetry.VehicleInfoProviderImpl
import com.r5companion.data.telemetry.kamereon.KamereonTelemetryProvider
import com.r5companion.data.trip.TripAutoDetectionManager
import com.r5companion.data.telemetry.TelemetryProvider
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.ChargingPlaceRepository
import com.r5companion.domain.repository.CloudAccountRepository
import com.r5companion.domain.repository.CsvFileWriter
import com.r5companion.domain.repository.RenaultCredentialsRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.SyncRepository
import com.r5companion.domain.repository.TelemetryRepository
import com.r5companion.domain.repository.TripAutoDetectionController
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.repository.VehicleInfoProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    @Named("mock")
    abstract fun bindMockTelemetryProvider(impl: MockTelemetryProvider): TelemetryProvider

    @Binds
    @Singleton
    @Named("kamereon")
    abstract fun bindKamereonTelemetryProvider(impl: KamereonTelemetryProvider): TelemetryProvider

    @Binds
    @Singleton
    @Named("active")
    abstract fun bindActiveTelemetryProvider(impl: ActiveTelemetryProvider): TelemetryProvider

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindRenaultCredentialsRepository(
        impl: RenaultCredentialsRepositoryImpl,
    ): RenaultCredentialsRepository

    @Binds
    @Singleton
    abstract fun bindTelemetryRepository(impl: TelemetryRepositoryImpl): TelemetryRepository

    @Binds
    @Singleton
    abstract fun bindTripRepository(impl: TripRepositoryImpl): TripRepository

    @Binds
    @Singleton
    abstract fun bindChargeRepository(impl: ChargeRepositoryImpl): ChargeRepository

    @Binds
    @Singleton
    abstract fun bindChargingPlaceRepository(
        impl: ChargingPlaceRepositoryImpl,
    ): ChargingPlaceRepository

    @Binds
    @Singleton
    abstract fun bindSyncRepository(impl: SyncRepositoryImpl): SyncRepository

    @Binds
    @Singleton
    abstract fun bindCloudAccountRepository(
        impl: CloudAccountRepositoryImpl,
    ): CloudAccountRepository

    @Binds
    @Singleton
    abstract fun bindCsvFileWriter(impl: AndroidCsvFileWriter): CsvFileWriter

    @Binds
    @Singleton
    abstract fun bindVehicleInfoProvider(impl: VehicleInfoProviderImpl): VehicleInfoProvider

    @Binds
    @Singleton
    abstract fun bindTripAutoDetectionController(
        impl: TripAutoDetectionManager,
    ): TripAutoDetectionController

    companion object {
        @Provides
        @Singleton
        fun provideSettingsDataStore(@ApplicationContext context: Context): SettingsDataStore =
            SettingsDataStore(context)

        @Provides
        @Singleton
        fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "r5_companion.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()

        @Provides
        @Singleton
        fun provideTripDao(database: AppDatabase): TripDao = database.tripDao()

        @Provides
        @Singleton
        fun provideTripPointDao(database: AppDatabase): TripPointDao = database.tripPointDao()

        @Provides
        @Singleton
        fun provideChargeDao(database: AppDatabase): ChargeDao = database.chargeDao()

        @Provides
        @Singleton
        fun provideChargingPlaceDao(database: AppDatabase): ChargingPlaceDao =
            database.chargingPlaceDao()
    }
}
