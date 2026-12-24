package com.activa73.evdata.ui.charges

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.data.geocoding.ChargeAddressResolver
import com.activa73.evdata.data.worker.SyncScheduling
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.isHomeCharge
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.usecase.ComputeChargeCostUseCase
import com.activa73.evdata.domain.usecase.Period
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChargeItem(
    val charge: Charge,
    val address: String,
)

data class ChargesJournalUiState(
    val charges: List<ChargeItem> = emptyList(),
    val totals: ChargeJournalTotals = ChargeJournalTotals(),
    val period: Period = Period.TOUT,
    val location: ChargeLocationFilter = ChargeLocationFilter.Tous,
    val locationOptions: List<ChargeLocationOption> = listOf(
        ChargeLocationOption(ChargeLocationFilter.Tous, "Tous"),
    ),
    val hasAnyCharges: Boolean = false,
)

@HiltViewModel
class ChargesViewModel @Inject constructor(
    private val chargeRepository: ChargeRepository,
    private val chargingPlaceRepository: ChargingPlaceRepository,
    private val settingsRepository: SettingsRepository,
    private val costUseCase: ComputeChargeCostUseCase,
    private val chargeAddressResolver: ChargeAddressResolver,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _addresses = MutableStateFlow<Map<String, String>>(emptyMap())
    private val requestedAddresses = mutableSetOf<String>()

    private val _period = MutableStateFlow(Period.TOUT)
    private val _location = MutableStateFlow<ChargeLocationFilter>(ChargeLocationFilter.Tous)

    private val realChargeItems: StateFlow<List<ChargeItem>> = combine(charges, _addresses) { list, addresses ->
        list.map { charge ->
            ChargeItem(
                charge = charge,
                address = addresses[charge.id] ?: chargeAddressResolver.fallback(charge),
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val journalState: StateFlow<ChargesJournalUiState> = combine(
        realChargeItems,
        _period,
        _location,
    ) { real, period, location ->
        val filteredReal = filterChargeItems(real, period, location)
        ChargesJournalUiState(
            charges = filteredReal,
            totals = chargeJournalTotals(filteredReal),
            period = period,
            location = location,
            locationOptions = chargeLocationOptions(real),
            hasAnyCharges = real.isNotEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChargesJournalUiState(),
    )

    init {
        viewModelScope.launch {
            charges.collect { list -> resolveMissingAddresses(list) }
        }
    }

    private fun resolveMissingAddresses(list: List<Charge>) {
        list.forEach { charge ->
            if (requestedAddresses.add(charge.id)) {
                viewModelScope.launch {
                    val address = chargeAddressResolver.resolve(charge)
                    _addresses.update { it + (charge.id to address) }
                }
            }
        }
    }

    fun updateChargeCost(id: String, costEur: Double) {
        if (!costEur.isFinite() || costEur < 0.0) return
        val realCharge = charges.value.firstOrNull { it.id == id } ?: return
        if (realCharge.isHomeCharge()) return
        viewModelScope.launch {
            chargeRepository.updateCharge(
                realCharge.copy(
                    costEur = costEur,
                    isSynced = false,
                ),
            )
            SyncScheduling.requestImmediate(appContext)
        }
    }

    fun updateChargeCategory(id: String, category: String) {
        val value = category.trim()
        if (value.isEmpty()) return

        val realCharge = charges.value.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            val updatedLocationType = when {
                value.equals("DOMICILE", ignoreCase = true) -> ChargeLocation.DOMICILE
                value.equals("TRAVAIL", ignoreCase = true) -> ChargeLocation.TRAVAIL
                realCharge.locationType == ChargeLocation.DOMICILE ||
                    realCharge.locationType == ChargeLocation.TRAVAIL -> ChargeLocation.EXTERIEUR
                else -> realCharge.locationType
            }
            var changed = false
            charges.value
                .filter { target -> isWithinChargeMargin(target, realCharge) }
                .forEach { target ->
                    val becomingHome = updatedLocationType == ChargeLocation.DOMICILE &&
                        (target.locationType != ChargeLocation.DOMICILE ||
                            target.locationName != value)
                    val updatedCost = if (
                        (target.costEur == null || becomingHome) &&
                        updatedLocationType == ChargeLocation.DOMICILE &&
                        target.endTime != null &&
                        target.energyAddedKwh != null
                    ) {
                        costUseCase(
                            energyKwh = target.energyAddedKwh ?: 0.0,
                            start = target.startTime,
                            end = target.endTime,
                            settings = settings,
                        )
                    } else {
                        target.costEur
                    }
                    if (target.locationName != value ||
                        target.locationType != updatedLocationType ||
                        target.costEur != updatedCost
                    ) {
                        chargeRepository.updateCharge(
                            target.copy(
                                locationName = value,
                                locationType = updatedLocationType,
                                costEur = updatedCost,
                                isSynced = false,
                            ),
                        )
                        changed = true
                    }
                }
            if (changed) {
                SyncScheduling.requestImmediate(appContext)
            }
            val latitude = realCharge.latitude
            val longitude = realCharge.longitude
            if (latitude != null && longitude != null) {
                val place = chargingPlaceRepository.findOrCreate(
                    latitude = latitude,
                    longitude = longitude,
                    defaultType = realCharge.locationType,
                )
                chargingPlaceRepository.rename(place.id, value)
            }
        }
    }

    fun updateChargeDriverLabel(id: String, label: String?) {
        val realCharge = charges.value.firstOrNull { it.id == id } ?: return
        val normalized = label?.trim()?.takeIf { it.isNotEmpty() }
        if (realCharge.driverLabel == normalized) return
        viewModelScope.launch {
            chargeRepository.updateCharge(
                realCharge.copy(
                    driverLabel = normalized,
                    isSynced = false,
                ),
            )
            SyncScheduling.requestImmediate(appContext)
        }
    }

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun selectLocation(location: ChargeLocationFilter) {
        _location.value = location
    }

    fun deleteCharge(id: String) {
        viewModelScope.launch {
            chargeRepository.deleteCharge(id)
            SyncScheduling.requestImmediate(appContext)
        }
    }
}
