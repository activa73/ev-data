package com.activa73.evdata.data.telemetry

import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.hasMeasurement
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.datetime.Clock
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Arbitrage explicite des sources :
 * - OBD prioritaire s'il est activé avec un MAC de dongle et qu'un snapshot est
 *   frais et valide ; sinon repli Kamereon si configuré, sinon indisponible ;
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
    @Named("obd") private val obdProvider: TelemetryProvider,
) : TelemetryProvider {

    private data class Selection(
        val source: TelemetrySource,
        val obdEnabled: Boolean,
        val obdMac: String?,
    ) {
        val obdRequested: Boolean
            get() = source != TelemetrySource.MOCK &&
                source != TelemetrySource.MQTT &&
                (obdEnabled || source == TelemetrySource.OBD)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeTelemetry(): Flow<TelemetrySnapshot> =
        combine(
            settingsRepository.settings.map { settings ->
                Selection(
                    source = settings.telemetrySource,
                    obdEnabled = settings.obdEnabled,
                    obdMac = settings.obdDeviceMacAddress?.trim()?.takeIf { it.isNotEmpty() },
                )
            },
            renaultCredentialsRepository.credentials.map { it.isConfigured },
        ) { selection, renaultConfigured -> selection to renaultConfigured }
            .distinctUntilChanged()
            .flatMapLatest { (selection, renaultConfigured) ->
                resolve(selection, renaultConfigured)
            }

    override suspend fun currentTelemetry(mode: TelemetryFetchMode): TelemetrySnapshot {
        val settings = settingsRepository.settings.first()
        val selection = Selection(
            source = settings.telemetrySource,
            obdEnabled = settings.obdEnabled,
            obdMac = settings.obdDeviceMacAddress?.trim()?.takeIf { it.isNotEmpty() },
        )
        val renaultConfigured = renaultCredentialsRepository.currentCredentials().isConfigured
        return when {
            selection.source == TelemetrySource.MOCK -> mockProvider.currentTelemetry(mode)
            selection.source == TelemetrySource.MQTT -> unavailableSnapshot(selection.source)
            selection.obdRequested && selection.obdMac != null -> {
                val obdSnapshot = obdProvider.currentTelemetry(mode)
                if (obdSnapshot.isFreshValidObd(Clock.System.now().toEpochMilliseconds())) {
                    obdSnapshot
                } else if (renaultConfigured) {
                    kamereonProvider.currentTelemetry(mode)
                } else {
                    unavailableSnapshot(selection.source)
                }
            }
            renaultConfigured && selection.source == TelemetrySource.KAMEREON ->
                kamereonProvider.currentTelemetry(mode)
            else -> unavailableSnapshot(selection.source)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun resolve(selection: Selection, renaultConfigured: Boolean): Flow<TelemetrySnapshot> = when {
        selection.source == TelemetrySource.MOCK -> mockProvider.observeTelemetry()
        selection.source == TelemetrySource.MQTT -> flowOf(unavailableSnapshot(selection.source))
        selection.obdRequested && selection.obdMac != null ->
            obdProvider.observeTelemetry().transformLatest { obdSnapshot ->
                if (obdSnapshot.isFreshValidObd(Clock.System.now().toEpochMilliseconds())) {
                    emit(obdSnapshot)
                } else if (renaultConfigured) {
                    emitAll(kamereonProvider.observeTelemetry())
                } else {
                    emit(unavailableSnapshot(selection.source))
                }
            }
        selection.obdRequested -> fallbackToKamereonOrUnavailable(selection.source, renaultConfigured)
        renaultConfigured && selection.source == TelemetrySource.KAMEREON ->
            kamereonProvider.observeTelemetry()
        else -> flowOf(unavailableSnapshot(selection.source))
    }

    private fun fallbackToKamereonOrUnavailable(
        source: TelemetrySource,
        renaultConfigured: Boolean,
    ): Flow<TelemetrySnapshot> = if (renaultConfigured) {
        kamereonProvider.observeTelemetry()
    } else {
        flowOf(unavailableSnapshot(source))
    }

    private fun unavailableSnapshot(source: TelemetrySource): TelemetrySnapshot = TelemetrySnapshot(
        timestamp = Clock.System.now(),
        source = source,
    )
}

internal const val OBD_SNAPSHOT_MAX_AGE_MS = 60_000L

/**
 * Un snapshot OBD est exploitable s'il porte au moins une mesure, que sa date
 * n'est pas dans le futur au-delà de la tolérance d'horloge et qu'il reste frais.
 */
internal fun TelemetrySnapshot.isFreshValidObd(
    nowMs: Long,
    maxAgeMs: Long = OBD_SNAPSHOT_MAX_AGE_MS,
): Boolean {
    if (source != TelemetrySource.OBD) return false
    val telemetry = obd ?: return false
    if (!telemetry.hasMeasurement()) return false
    val timestampMs = timestamp.toEpochMilliseconds()
    if (timestampMs > nowMs + OBD_CLOCK_SKEW_TOLERANCE_MS) return false
    return nowMs - timestampMs <= maxAgeMs
}

private const val OBD_CLOCK_SKEW_TOLERANCE_MS = 5_000L
