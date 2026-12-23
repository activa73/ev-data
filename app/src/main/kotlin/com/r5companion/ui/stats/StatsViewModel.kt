package com.r5companion.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r5companion.domain.model.Charge
import com.r5companion.domain.model.Trip
import com.r5companion.domain.model.UserSettings
import com.r5companion.domain.repository.ChargeRepository
import com.r5companion.domain.repository.SettingsRepository
import com.r5companion.domain.repository.TripRepository
import com.r5companion.domain.usecase.BuildPeriodComparisonUseCase
import com.r5companion.domain.usecase.BuildPeriodSummaryUseCase
import com.r5companion.domain.usecase.BuildAllTimeStatsUseCase
import com.r5companion.domain.usecase.BuildMonthlyStatsUseCase
import com.r5companion.domain.usecase.BuildWeeklyStatsUseCase
import com.r5companion.domain.usecase.BuildYearlyStatsUseCase
import com.r5companion.domain.usecase.CsvFiles
import com.r5companion.domain.usecase.ExportCsvUseCase
import com.r5companion.domain.usecase.AllTimeStats
import com.r5companion.domain.usecase.MonthlyStats
import com.r5companion.domain.usecase.Period
import com.r5companion.domain.usecase.PeriodComparison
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val tripRepository: TripRepository,
    private val chargeRepository: ChargeRepository,
    settingsRepository: SettingsRepository,
    private val summaryUseCase: BuildPeriodSummaryUseCase,
    private val comparisonUseCase: BuildPeriodComparisonUseCase,
    private val weeklyStatsUseCase: BuildWeeklyStatsUseCase,
    private val monthlyStatsUseCase: BuildMonthlyStatsUseCase,
    private val yearlyStatsUseCase: BuildYearlyStatsUseCase,
    private val allTimeStatsUseCase: BuildAllTimeStatsUseCase,
    private val exportCsvUseCase: ExportCsvUseCase,
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()

    private val _period = MutableStateFlow(Period.MOIS)
    val period: StateFlow<Period> = _period.asStateFlow()

    private val _referenceDate = MutableStateFlow(LocalDate.now(zone))
    val referenceDate: StateFlow<LocalDate> = _referenceDate.asStateFlow()

    private val _exportEvent = MutableSharedFlow<CsvFiles>()
    val exportEvent = _exportEvent.asSharedFlow()

    val summary = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        settingsRepository.settings,
        _period,
        _referenceDate,
    ) { trips: List<Trip>, charges: List<Charge>, settings: UserSettings, period: Period, date: LocalDate ->
        summaryUseCase(
            trips,
            charges,
            period,
            settings,
            now = date.toReferenceInstant(zone),
            zone = zone,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = com.r5companion.domain.usecase.PeriodSummary(
            period = Period.MOIS,
            tripCount = 0,
            distanceKm = 0.0,
            durationSec = 0L,
            energyConsumedKwh = 0.0,
            regeneratedKwh = 0.0,
            netEnergyKwh = 0.0,
            consumptionKwh100Km = null,
            chargedKwh = 0.0,
            chargeCount = 0,
            electricityCostEur = 0.0,
            averageChargeCostEur = null,
            costPer100KmEur = null,
            thermalCostEur = 0.0,
            savingsEur = 0.0,
        ),
    )

    val comparison: StateFlow<PeriodComparison?> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        settingsRepository.settings,
        _period,
        _referenceDate,
    ) { trips: List<Trip>, charges: List<Charge>, settings: UserSettings, period: Period, date: LocalDate ->
        comparisonUseCase(
            trips = trips,
            charges = charges,
            period = period,
            settings = settings,
            referenceDate = date,
            today = LocalDate.now(zone),
            zone = zone,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val weeklyStats: StateFlow<WeeklyStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        _referenceDate,
    ) { trips: List<Trip>, charges: List<Charge>, date: LocalDate ->
        weeklyStatsUseCase(trips, charges, date.toReferenceInstant(zone), zone)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = weeklyStatsUseCase(
            emptyList(),
            emptyList(),
            _referenceDate.value.toReferenceInstant(zone),
            zone,
        ),
    )

    val monthlyStats: StateFlow<MonthlyStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        _referenceDate,
    ) { trips: List<Trip>, charges: List<Charge>, date: LocalDate ->
        monthlyStatsUseCase(trips, charges, date.toReferenceInstant(zone), zone)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = monthlyStatsUseCase(
            emptyList(),
            emptyList(),
            _referenceDate.value.toReferenceInstant(zone),
            zone,
        ),
    )

    val yearlyStats: StateFlow<YearlyStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
        _referenceDate,
    ) { trips: List<Trip>, charges: List<Charge>, date: LocalDate ->
        yearlyStatsUseCase(trips, charges, date.toReferenceInstant(zone), zone)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = yearlyStatsUseCase(
            emptyList(),
            emptyList(),
            _referenceDate.value.toReferenceInstant(zone),
            zone,
        ),
    )

    val allTimeStats: StateFlow<AllTimeStats> = combine(
        tripRepository.observeTrips(),
        chargeRepository.observeCharges(),
    ) { trips: List<Trip>, charges: List<Charge> ->
        allTimeStatsUseCase(trips, charges)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = allTimeStatsUseCase(emptyList(), emptyList()),
    )

    val trips: StateFlow<List<Trip>> = tripRepository.observeTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun goToPreviousPeriod() = shiftReferenceDate(-1)

    fun goToNextPeriod() = shiftReferenceDate(1)

    private fun shiftReferenceDate(direction: Int) {
        val period = _period.value
        if (period == Period.TOUT) return
        _referenceDate.update { date -> shiftReferenceDate(period, date, direction) }
    }

    fun exportCsv() {
        viewModelScope.launch {
            _exportEvent.emit(exportCsvUseCase(trips.value, charges.value))
        }
    }

}
