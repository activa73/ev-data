package com.r5companion.ui.charges

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.data.datastore.VehicleProfilePresets
import com.r5companion.data.geocoding.ChargeAddressResolver
import com.r5companion.domain.model.Charge
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.ChargingPlaceRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.usecase.Period
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChargeItem(
    val charge: Charge,
    val address: String,
    val isSimulation: Boolean,
)

data class ChargesJournalUiState(
    val charges: List<ChargeItem> = emptyList(),
    val simulations: List<ChargeItem> = emptyList(),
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
    settingsRepository: SettingsRepository,
    private val chargeAddressResolver: ChargeAddressResolver,
) : ViewModel() {

    private val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val simulationCosts = MutableStateFlow<Map<String, Double>>(emptyMap())
    private val simulationCategories = MutableStateFlow<Map<String, String>>(emptyMap())

    private val simulations: StateFlow<List<Charge>> = combine(
        settingsRepository.activeVehicleSpecs,
        simulationCosts,
        simulationCategories,
    ) { specs, costOverrides, categoryOverrides ->
        buildSimulatedCharges(specs).map { charge ->
            charge.copy(
                costEur = costOverrides[charge.id] ?: charge.costEur,
                locationName = categoryOverrides[charge.id] ?: charge.locationName,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildSimulatedCharges(VehicleProfilePresets.default()),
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
                isSimulation = false,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    private val simulationItems: StateFlow<List<ChargeItem>> = combine(simulations, _addresses) { list, addresses ->
        list.map { charge ->
            ChargeItem(
                charge = charge,
                address = addresses[charge.id] ?: chargeAddressResolver.fallback(charge),
                isSimulation = true,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildSimulatedCharges(VehicleProfilePresets.default()).map { charge ->
            ChargeItem(
                charge = charge,
                address = chargeAddressResolver.fallback(charge),
                isSimulation = true,
            )
        },
    )

    val journalState: StateFlow<ChargesJournalUiState> = combine(
        realChargeItems,
        simulationItems,
        _period,
        _location,
    ) { real, simulations, period, location ->
        val filteredReal = filterChargeItems(real, period, location)
        val filteredSimulations = filterChargeItems(simulations, period, location)
        ChargesJournalUiState(
            charges = filteredReal,
            simulations = filteredSimulations,
            totals = chargeJournalTotals(filteredReal),
            period = period,
            location = location,
            locationOptions = chargeLocationOptions(real + simulations),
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
        viewModelScope.launch {
            simulations.collect { list -> resolveMissingAddresses(list) }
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
        val realCharge = charges.value.firstOrNull { it.id == id }
        if (realCharge != null) {
            viewModelScope.launch {
                chargeRepository.updateCharge(
                    realCharge.copy(
                        costEur = costEur,
                        isSynced = false,
                    ),
                )
            }
        } else if (simulations.value.any { it.id == id }) {
            simulationCosts.update { costs -> costs + (id to costEur) }
        }
    }

    fun updateChargeCategory(id: String, category: String) {
        val value = category.trim()
        if (value.isEmpty()) return

        val realCharge = charges.value.firstOrNull { it.id == id }
        if (realCharge != null) {
            viewModelScope.launch {
                charges.value
                    .filter { target -> isWithinChargeMargin(target, realCharge) }
                    .forEach { target ->
                        if (target.locationName != value) {
                            chargeRepository.updateCharge(
                                target.copy(locationName = value, isSynced = false),
                            )
                        }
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
            return
        }

        val simulationCharge = simulations.value.firstOrNull { it.id == id } ?: return
        val matchingIds = simulations.value
            .filter { candidate -> isWithinChargeMargin(candidate, simulationCharge) }
            .map { it.id }
            .toSet()
        simulationCategories.update { current ->
            matchingIds.fold(current) { map, chargeId -> map + (chargeId to value) }
        }
    }

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun selectLocation(location: ChargeLocationFilter) {
        _location.value = location
    }

    fun deleteCharge(id: String) {
        viewModelScope.launch { chargeRepository.deleteCharge(id) }
    }
}
