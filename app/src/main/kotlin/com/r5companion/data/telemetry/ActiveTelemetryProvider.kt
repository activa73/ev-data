package com.r5companion.data.telemetry

import android.util.Log
import com.r5companion.BuildConfig
import com.r5companion.domain.model.TelemetryFetchMode
import com.r5companion.domain.model.TelemetrySnapshot
import com.r5companion.domain.model.TelemetrySource
import com.r5companion.domain.repository.RenaultCredentialsRepository
import com.r5companion.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Arbitrage des sources :
 * - UserSettings.telemetrySource pilote le provider actif (MOCK par défaut) ;
 * - si KAMEREON est sélectionné mais non configuré en debug (USE_MOCK_TELEMETRY=true),
 *   repli propre sur Mock pour rester utilisable sans identifiants réels.
 */
@Singleton
class ActiveTelemetryProvider @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val renaultCredentialsRepository: RenaultCredentialsRepository,
    @Named("mock") private val mockProvider: TelemetryProvider,
    @Named("kamereon") private val kamereonProvider: TelemetryProvider,
) : TelemetryProvider {

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeTelemetry(): Flow<TelemetrySnapshot> =
        combine(
            settingsRepository.settings.map { it.telemetrySource },
            renaultCredentialsRepository.credentials.map { it.isConfigured },
        ) { source, renaultConfigured -> source to renaultConfigured }
            .distinctUntilChanged()
            .flatMapLatest { (source, renaultConfigured) -> resolve(source, renaultConfigured) }

    override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot {
        val source = settingsRepository.settings.first().telemetrySource
        val renaultConfigured = renaultCredentialsRepository.currentCredentials().isConfigured
        return when {
            source == TelemetrySource.MOCK -> mockProvider.currentTelemetry(mode)
            source == TelemetrySource.KAMEREON && (renaultConfigured || !fallbackToMockWhenUnconfigured()) ->
                kamereonProvider.currentTelemetry(mode)
            source == TelemetrySource.KAMEREON -> {
                Log.d(TAG, "Kamereon non configuré en debug, repli temporaire sur Mock")
                mockProvider.currentTelemetry(mode).copy(source = TelemetrySource.MOCK)
            }
            else -> {
                Log.w(TAG, "Source $source non implémentée, repli sur Mock")
                mockProvider.currentTelemetry(mode).copy(source = TelemetrySource.MOCK)
            }
        }
    }

    private fun resolve(source: TelemetrySource, renaultConfigured: Boolean): Flow<TelemetrySnapshot> = when {
        source == TelemetrySource.MOCK -> mockProvider.observeTelemetry()
        source == TelemetrySource.KAMEREON && (renaultConfigured || !fallbackToMockWhenUnconfigured()) ->
            kamereonProvider.observeTelemetry()
        source == TelemetrySource.KAMEREON -> {
            Log.d(TAG, "Kamereon non configuré en debug, repli temporaire sur Mock")
            mockProvider.observeTelemetry().map { it.copy(source = TelemetrySource.MOCK) }
        }
        else -> {
            Log.w(TAG, "Source $source non implémentée, repli sur Mock")
            mockProvider.observeTelemetry().map { it.copy(source = TelemetrySource.MOCK) }
        }
    }

    private fun fallbackToMockWhenUnconfigured(): Boolean =
        BuildConfig.DEBUG && BuildConfig.USE_MOCK_TELEMETRY

    private companion object {
        const val TAG = "ActiveTelemetry"
    }
}
