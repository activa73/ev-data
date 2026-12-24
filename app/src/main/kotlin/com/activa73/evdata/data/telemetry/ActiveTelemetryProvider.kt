package com.activa73.evdata.data.telemetry

import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Arbitrage explicite des sources :
 * - KAMEREON par défaut : télémétrie réelle, ou indisponible si les identifiants manquent ;
 * - MOCK uniquement si sélectionné volontairement (démo locale, sans synchro ni détection auto) ;
 * - aucun repli silencieux vers Mock.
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
            source == TelemetrySource.KAMEREON && renaultConfigured ->
                kamereonProvider.currentTelemetry(mode)
            else -> unavailableSnapshot(source)
        }
    }

    private fun resolve(source: TelemetrySource, renaultConfigured: Boolean): Flow<TelemetrySnapshot> = when {
        source == TelemetrySource.MOCK -> mockProvider.observeTelemetry()
        source == TelemetrySource.KAMEREON && renaultConfigured -> kamereonProvider.observeTelemetry()
        else -> flowOf(unavailableSnapshot(source))
    }

    private fun unavailableSnapshot(source: TelemetrySource): TelemetrySnapshot = TelemetrySnapshot(
        timestamp = Clock.System.now(),
        source = source,
    )
}
