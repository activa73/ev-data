package com.activa73.evdata.core.di

import android.content.Context
import androidx.room.Room
import com.activa73.evdata.data.datastore.SettingsDataStore
import com.activa73.evdata.data.export.AndroidCsvFileWriter
import com.activa73.evdata.data.local.dao.ChargeDao
import com.activa73.evdata.data.local.dao.ChargeSampleDao
import com.activa73.evdata.data.local.dao.ChargingPlaceDao
import com.activa73.evdata.data.local.dao.TripDao
import com.activa73.evdata.data.local.dao.TripPointDao
import com.activa73.evdata.data.local.db.AppDatabase
import com.activa73.evdata.data.local.db.MIGRATION_1_2
import com.activa73.evdata.data.local.db.MIGRATION_2_3
import com.activa73.evdata.data.local.db.MIGRATION_3_4
import com.activa73.evdata.data.local.db.MIGRATION_4_5
import com.activa73.evdata.data.local.db.MIGRATION_5_6
import com.activa73.evdata.data.local.db.MIGRATION_6_7
import com.activa73.evdata.data.repository.BackupRepositoryImpl
import com.activa73.evdata.data.repository.ChargeRepositoryImpl
import com.activa73.evdata.data.repository.ChargeSampleRepositoryImpl
import com.activa73.evdata.data.repository.ChargingPlaceRepositoryImpl
import com.activa73.evdata.data.repository.CloudAccountRepositoryImpl
import com.activa73.evdata.data.repository.RenaultCredentialsRepositoryImpl
import com.activa73.evdata.data.repository.SettingsRepositoryImpl
import com.activa73.evdata.data.repository.SyncRepositoryImpl
import com.activa73.evdata.data.repository.TelemetryRepositoryImpl
import com.activa73.evdata.data.repository.TripRepositoryImpl
import com.activa73.evdata.data.telemetry.ActiveTelemetryProvider
import com.activa73.evdata.data.telemetry.MockTelemetryProvider
import com.activa73.evdata.data.telemetry.VehicleInfoProviderImpl
import com.activa73.evdata.data.telemetry.kamereon.KamereonTelemetryProvider
import com.activa73.evdata.data.telemetry.obd.BluetoothSppObdTransport
import com.activa73.evdata.data.telemetry.obd.ObdConnectionSupervisor
import com.activa73.evdata.data.telemetry.obd.ObdDeviceAccess
import com.activa73.evdata.data.telemetry.obd.ObdConnectionGateway
import com.activa73.evdata.data.telemetry.obd.ObdTelemetryProvider
import com.activa73.evdata.data.telemetry.obd.ObdTransportFactory
import com.activa73.evdata.data.telemetry.obd.ObdTransportTimeouts
import com.activa73.evdata.data.telemetry.obd.capture.ObdCaptureManager
import com.activa73.evdata.data.trip.TripAutoDetectionManager
import com.activa73.evdata.data.telemetry.TelemetryProvider
import com.activa73.evdata.domain.repository.BackupRepository
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargeSampleRepository
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.repository.CloudAccountRepository
import com.activa73.evdata.domain.repository.CsvFileWriter
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.SyncRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripAutoDetectionController
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.repository.VehicleInfoProvider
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
    @Named("obd")
    abstract fun bindObdTelemetryProvider(impl: ObdTelemetryProvider): TelemetryProvider

    @Binds
    @Singleton
    abstract fun bindObdConnectionGateway(impl: ObdTelemetryProvider): ObdConnectionGateway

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
    abstract fun bindChargeSampleRepository(
        impl: ChargeSampleRepositoryImpl,
    ): ChargeSampleRepository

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
    abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository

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
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                )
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

        @Provides
        @Singleton
        fun provideChargeSampleDao(database: AppDatabase): ChargeSampleDao =
            database.chargeSampleDao()

        @Provides
        @Singleton
        fun provideObdTransportFactory(@ApplicationContext context: Context): ObdTransportFactory {
            val timeouts = ObdTransportTimeouts()
            return ObdTransportFactory { macAddress ->
                BluetoothSppObdTransport(
                    context = context,
                    macAddress = macAddress,
                    timeouts = timeouts,
                )
            }
        }

        @Provides
        @Singleton
        fun provideObdConnectionSupervisor(
            transportFactory: ObdTransportFactory,
            deviceAccess: ObdDeviceAccess,
        ): ObdConnectionSupervisor = ObdConnectionSupervisor(
            transportFactory = transportFactory,
            deviceAccess = deviceAccess,
        )

        @Provides
        @Singleton
        fun provideObdCaptureManager(
            transportFactory: ObdTransportFactory,
            settingsRepository: SettingsRepository,
            deviceAccess: ObdDeviceAccess,
        ): ObdCaptureManager = ObdCaptureManager(
            transportFactory = transportFactory,
            settingsRepository = settingsRepository,
            deviceAccess = deviceAccess,
        )
    }
}
