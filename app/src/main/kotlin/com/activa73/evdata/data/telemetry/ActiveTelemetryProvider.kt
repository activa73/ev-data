package com.activa73.evdata.data.telemetry

import com.activa73.evdata.data.telemetry.obd.ObdDeviceAccess
import com.activa73.evdata.domain.model.TelemetryFetchMode
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.TelemetrySource
import com.activa73.evdata.domain.model.hasMeasurement
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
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
class ActiveTelemetryProvider(
    private val settingsRepository: SettingsRepository,
    private val renaultCredentialsRepository: RenaultCredentialsRepository,
    private val mockProvider: TelemetryProvider,
    private val kamereonProvider: TelemetryProvider,
    private val obdProvider: TelemetryProvider,
    private val obdMaxAgeMs: Long = OBD_SNAPSHOT_MAX_AGE_MS,
    private val obdDeviceAccess: ObdDeviceAccess = ObdDeviceAccess(),
) : TelemetryProvider {

    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        renaultCredentialsRepository: RenaultCredentialsRepository,
        @Named("mock") mockProvider: TelemetryProvider,
        @Named("kamereon") kamereonProvider: TelemetryProvider,
        @Named("obd") obdProvider: TelemetryProvider,
        obdDeviceAccess: ObdDeviceAccess,
    ) : this(
        settingsRepository = settingsRepository,
        renaultCredentialsRepository = renaultCredentialsRepository,
        mockProvider = mockProvider,
        kamereonProvider = kamereonProvider,
        obdProvider = obdProvider,
        obdMaxAgeMs = OBD_SNAPSHOT_MAX_AGE_MS,
        obdDeviceAccess = obdDeviceAccess,
    )

    private data class Selection(
        val source: TelemetrySource,
        val obdEnabled: Boolean,
        val obdMac: String?,
        val captureActive: Boolean = false,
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
            obdDeviceAccess.captureActive,
        ) { selection, renaultConfigured, captureActive ->
            selection.copy(captureActive = captureActive) to renaultConfigured
        }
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
            captureActive = obdDeviceAccess.captureActive.value,
        )
        val renaultConfigured = renaultCredentialsRepository.currentCredentials().isConfigured
        return when {
            selection.source == TelemetrySource.MOCK -> mockProvider.currentTelemetry(mode)
            selection.source == TelemetrySource.MQTT -> unavailableSnapshot(selection.source)
            selection.obdRequested && selection.captureActive ->
                if (renaultConfigured) {
                    kamereonProvider.currentTelemetry(mode)
                } else {
                    unavailableSnapshot(selection.source)
                }
            selection.obdRequested && selection.obdMac != null -> {
                val obdSnapshot = obdProvider.currentTelemetry(mode)
                if (obdSnapshot.isFreshValidObd(Clock.System.now().toEpochMilliseconds(), obdMaxAgeMs)) {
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
        selection.obdRequested && selection.captureActive ->
            fallbackToKamereonOrUnavailable(selection.source, renaultConfigured)
        selection.obdRequested && selection.obdMac != null ->
            obdProvider.observeTelemetry().transformLatest { obdSnapshot ->
                // Même base temporelle pour la validité et le minuteur TTL.
                val nowMs = Clock.System.now().toEpochMilliseconds()
                val remainingMs = obdSnapshot.obdFreshnessRemainingMs(nowMs, obdMaxAgeMs)
                if (remainingMs != null) {
                    emit(obdSnapshot)
                    // Même si le flux OBD cesse d'émettre, le TTL déclenche le repli.
                    if (remainingMs > 0L) delay(remainingMs)
                }
                if (renaultConfigured) {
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

/**
 * TTL explicite d'un snapshot OBD : 60 s, soit 6 cycles du polling par défaut
 * (10 s) ou davantage que les cycles DRIVE_FAST/CHARGE, pour absorber un cycle
 * lent sans masquer Kamereon en cas de coupure SPP prolongée.
 */
internal const val OBD_SNAPSHOT_MAX_AGE_MS = 60_000L

/**
 * Un snapshot OBD est exploitable s'il porte au moins une mesure, que sa date
 * n'est pas dans le futur au-delà de la tolérance d'horloge et qu'il reste frais.
 */
internal fun TelemetrySnapshot.isFreshValidObd(
    nowMs: Long,
    maxAgeMs: Long = OBD_SNAPSHOT_MAX_AGE_MS,
): Boolean = obdFreshnessRemainingMs(nowMs, maxAgeMs) != null

/**
 * Temps restant avant expiration du TTL, calculé sur l'horodatage du snapshot
 * et la même horloge `nowMs` que [isFreshValidObd]. `null` si le snapshot
 * n'est pas exploitable ; `0` s'il expire à cet instant précis.
 */
internal fun TelemetrySnapshot.obdFreshnessRemainingMs(
    nowMs: Long,
    maxAgeMs: Long = OBD_SNAPSHOT_MAX_AGE_MS,
): Long? {
    if (source != TelemetrySource.OBD) return null
    val telemetry = obd ?: return null
    if (!telemetry.hasMeasurement()) return null
    val timestampMs = timestamp.toEpochMilliseconds()
    if (timestampMs > nowMs + OBD_CLOCK_SKEW_TOLERANCE_MS) return null
    val remainingMs = maxAgeMs - (nowMs - timestampMs)
    return if (remainingMs < 0L) null else remainingMs
}

private const val OBD_CLOCK_SKEW_TOLERANCE_MS = 5_000L
