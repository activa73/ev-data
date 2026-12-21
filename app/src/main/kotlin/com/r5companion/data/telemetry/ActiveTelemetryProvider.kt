package com.r5companion.data.telemetry

import android.util.Log
import com.r5companion.BuildConfig
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Arbitrage des sources :
 * - en debug/test, BuildConfig.USE_MOCK_TELEMETRY=true force MOCK ;
 * - sinon, UserSettings.telemetrySource pilote le provider actif.
 * Les providers non encore implémentés replient proprement sur Mock.
 */
@Singleton
class ActiveTelemetryProvider @Inject constructor(
    private val settingsRepository: SettingsRepository,
    @Named("mock") private val mockProvider: TelemetryProvider,
    @Named("kamereon") private val kamereonProvider: TelemetryProvider,
) : TelemetryProvider {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeTelemetry(): Flow<TelemetrySnapshot> =
        settingsRepository.settings
            .map { it.telemetrySource }
            .distinctUntilChanged()
            .flatMapLatest { source -> resolve(source) }

    override suspend fun currentTelemetry(): TelemetrySnapshot {
        val source = settingsRepository.settings.first().telemetrySource
        return when {
            forceMock() -> mockProvider.currentTelemetry().copy(source = TelemetrySource.MOCK)
            source == TelemetrySource.MOCK -> mockProvider.currentTelemetry()
            source == TelemetrySource.KAMEREON -> kamereonProvider.currentTelemetry()
            else -> {
                Log.w(TAG, "Source $source non implémentée, repli sur Mock")
                mockProvider.currentTelemetry().copy(source = TelemetrySource.MOCK)
            }
        }
    }

    private fun resolve(source: TelemetrySource): Flow<TelemetrySnapshot> = when {
        forceMock() -> {
            Log.d(TAG, "Mock forcé par BuildConfig.USE_MOCK_TELEMETRY (debug)")
            mockProvider.observeTelemetry().map { it.copy(source = TelemetrySource.MOCK) }
        }
        source == TelemetrySource.MOCK -> mockProvider.observeTelemetry()
        source == TelemetrySource.KAMEREON -> kamereonProvider.observeTelemetry()
        else -> {
            Log.w(TAG, "Source $source non implémentée, repli sur Mock")
            mockProvider.observeTelemetry().map { it.copy(source = TelemetrySource.MOCK) }
        }
    }

    private fun forceMock(): Boolean = BuildConfig.DEBUG && BuildConfig.USE_MOCK_TELEMETRY

    private companion object {
        const val TAG = "ActiveTelemetry"
    }
}
