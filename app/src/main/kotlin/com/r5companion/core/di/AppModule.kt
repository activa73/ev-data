package com.r5companion.core.di

import com.r5companion.data.datastore.SettingsDataStore
import com.r5companion.data.repository.SettingsRepositoryImpl
import com.r5companion.data.repository.TelemetryRepositoryImpl
import com.r5companion.data.telemetry.ActiveTelemetryProvider
import com.r5companion.data.telemetry.MockTelemetryProvider
import com.r5companion.data.telemetry.TelemetryProvider
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TelemetryRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ActivityRetainedComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ActivityRetainedScoped
import dagger.hilt.components.SingletonComponent
import android.content.Context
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
    @Named("active")
    abstract fun bindActiveTelemetryProvider(impl: ActiveTelemetryProvider): TelemetryProvider

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    companion object {
        @Provides
        @Singleton
        fun provideSettingsDataStore(@ApplicationContext context: Context): SettingsDataStore =
            SettingsDataStore(context)
    }
}

@Module
@InstallIn(ActivityRetainedComponent::class)
abstract class RepositoryModule {

    @Binds
    @ActivityRetainedScoped
    abstract fun bindTelemetryRepository(impl: TelemetryRepositoryImpl): TelemetryRepository
}
