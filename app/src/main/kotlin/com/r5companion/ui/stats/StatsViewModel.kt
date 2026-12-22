package com.r5companion.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.usecase.BuildPeriodSummaryUseCase
import com.r5companion.domain.usecase.BuildMonthlyStatsUseCase
import com.r5companion.domain.usecase.BuildWeeklyStatsUseCase
import com.r5companion.domain.usecase.BuildYearlyStatsUseCase
import com.r5companion.domain.usecase.CsvFiles
import com.r5companion.domain.usecase.ExportCsvUseCase
import com.r5companion.domain.usecase.MonthlyStats
import com.r5companion.domain.usecase.Period
import com.r5companion.domain.usecase.WeeklyStats
import com.r5companion.domain.usecase.YearlyStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    settingsRepository: SettingsRepository,
    private val summaryUseCase: BuildPeriodSummaryUseCase,
    private val weeklyStatsUseCase: BuildWeeklyStatsUseCase,
    private val monthlyStatsUseCase: BuildMonthlyStatsUseCase,
    private val yearlyStatsUseCase: BuildYearlyStatsUseCase,
    private val exportCsvUseCase: ExportCsvUseCase,
) : ViewModel() {

    private val _period = MutableStateFlow(Period.MOIS)
    val period: StateFlow<Period> = _period.asStateFlow()

    private val _exportEvent = MutableSharedFlow<CsvFiles>()
    val exportEvent = _exportEvent.asSharedFlow()

    val summary = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        settingsRepository.settings,
        _period,
    ) { trips: List<Trip>, charges: List<Charge>, settings: UserSettings, period: Period ->
        summaryUseCase(trips, charges, period, settings)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = com.r5companion.domain.usecase.PeriodSummary(
            period = Period.MOIS,
            tripCount = 0,
            distanceKm = 0.0,
            durationSec = 0L,
            energyConsumedKwh = 0.0,
            consumptionKwh100Km = null,
            chargedKwh = 0.0,
            electricityCostEur = 0.0,
            thermalCostEur = 0.0,
            savingsEur = 0.0,
        ),
    )

    val weeklyStats: StateFlow<WeeklyStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
    ) { trips: List<Trip>, charges: List<Charge> ->
        weeklyStatsUseCase(trips, charges)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = weeklyStatsUseCase(emptyList(), emptyList()),
    )

    val monthlyStats: StateFlow<MonthlyStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
    ) { trips: List<Trip>, charges: List<Charge> ->
        monthlyStatsUseCase(trips, charges)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = monthlyStatsUseCase(emptyList(), emptyList()),
    )

    val yearlyStats: StateFlow<YearlyStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
    ) { trips: List<Trip>, charges: List<Charge> ->
        yearlyStatsUseCase(trips, charges)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = yearlyStatsUseCase(emptyList(), emptyList()),
    )

    val trips: StateFlow<List<Trip>> = tripRepository.observeTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun exportCsv() {
        viewModelScope.launch {
            _exportEvent.emit(exportCsvUseCase(trips.value, charges.value))
        }
    }

}
