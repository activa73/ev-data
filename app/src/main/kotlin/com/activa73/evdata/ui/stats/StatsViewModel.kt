package com.activa73.evdata.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.TelemetrySnapshot
import com.activa73.evdata.domain.model.Trip
import com.activa73.evdata.domain.model.UserSettings
import com.activa73.evdata.domain.repository.ChargeRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.repository.TelemetryRepository
import com.activa73.evdata.domain.repository.TripRepository
import com.activa73.evdata.domain.usecase.BuildPeriodComparisonUseCase
import com.activa73.evdata.domain.usecase.BuildPeriodSummaryUseCase
import com.activa73.evdata.domain.usecase.BuildAllTimeStatsUseCase
import com.activa73.evdata.domain.usecase.BuildMonthlyStatsUseCase
import com.activa73.evdata.domain.usecase.BuildWeeklyStatsUseCase
import com.activa73.evdata.domain.usecase.AnalyzeTemperatureConsumptionUseCase
import com.activa73.evdata.domain.usecase.BuildYearlyStatsUseCase
import com.activa73.evdata.domain.usecase.EstimateRealRangeUseCase
import com.activa73.evdata.domain.usecase.ExportWorkbookUseCase
import com.activa73.evdata.domain.usecase.RealRangeEstimate
import com.activa73.evdata.domain.usecase.TemperatureConsumptionAnalysis
import com.activa73.evdata.domain.usecase.WorkbookExport
import com.activa73.evdata.domain.usecase.AllTimeStats
import com.activa73.evdata.domain.usecase.MonthlyStats
import com.activa73.evdata.domain.usecase.Period
import com.activa73.evdata.domain.usecase.PeriodComparison
import com.activa73.evdata.domain.usecase.WeeklyStats
import com.activa73.evdata.domain.usecase.YearlyStats
import com.activa73.evdata.ui.charges.ChargeLocationFilter
import com.activa73.evdata.ui.charges.ChargeLocationOption
import com.activa73.evdata.ui.charges.chargeLocationOptionsFromCharges
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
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
    private val telemetryRepository: TelemetryRepository,
    private val settingsRepository: SettingsRepository,
    private val summaryUseCase: BuildPeriodSummaryUseCase,
    private val comparisonUseCase: BuildPeriodComparisonUseCase,
    private val weeklyStatsUseCase: BuildWeeklyStatsUseCase,
    private val monthlyStatsUseCase: BuildMonthlyStatsUseCase,
    private val yearlyStatsUseCase: BuildYearlyStatsUseCase,
    private val allTimeStatsUseCase: BuildAllTimeStatsUseCase,
    private val exportWorkbookUseCase: ExportWorkbookUseCase,
    private val estimateRealRangeUseCase: EstimateRealRangeUseCase,
    private val analyzeTemperatureConsumptionUseCase: AnalyzeTemperatureConsumptionUseCase,
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()

    private val _period = MutableStateFlow(Period.MOIS)
    val period: StateFlow<Period> = _period.asStateFlow()

    private val _referenceDate = MutableStateFlow(LocalDate.now(zone))
    val referenceDate: StateFlow<LocalDate> = _referenceDate.asStateFlow()

    private val _driverFilter = MutableStateFlow<DriverFilter>(DriverFilter.Tous)
    val driverFilter: StateFlow<DriverFilter> = _driverFilter.asStateFlow()

    private val _locationFilter = MutableStateFlow<ChargeLocationFilter>(ChargeLocationFilter.Tous)
    val locationFilter: StateFlow<ChargeLocationFilter> = _locationFilter.asStateFlow()

    private val _exportEvent = MutableSharedFlow<WorkbookExport>()
    val exportEvent = _exportEvent.asSharedFlow()

    private val trips: StateFlow<List<Trip>> = tripRepository.observeTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val charges: StateFlow<List<Charge>> = chargeRepository.observeCharges()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val telemetrySnapshot: StateFlow<TelemetrySnapshot?> = telemetryRepository
        .observeSnapshot()
        .map<TelemetrySnapshot, TelemetrySnapshot?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val driverOptions: StateFlow<List<DriverFilterOption>> = combine(trips, charges) { tripList, chargeList ->
        driverFilterOptions(tripList, chargeList)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = listOf(DriverFilterOption(DriverFilter.Tous, "Tous")),
    )

    val locationOptions: StateFlow<List<ChargeLocationOption>> = charges
        .map { chargeList -> chargeLocationOptionsFromCharges(chargeList) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = listOf(ChargeLocationOption(ChargeLocationFilter.Tous, "Tous")),
        )

    private val filteredData: StateFlow<FilteredStatsData> = combine(
        trips,
        charges,
        _driverFilter,
        _locationFilter,
    ) { tripList, chargeList, filter, locationFilter ->
        filterStatsData(tripList, chargeList, filter, locationFilter)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FilteredStatsData(emptyList(), emptyList()),
    )

    val summary = combine(
        filteredData,
        settingsRepository.settings,
        _period,
        _referenceDate,
    ) { data, settings: UserSettings, period: Period, date: LocalDate ->
        summaryUseCase(
            data.trips,
            data.charges,
            period,
            settings,
            now = date.toReferenceInstant(zone),
            zone = zone,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = com.activa73.evdata.domain.usecase.PeriodSummary(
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
        filteredData,
        settingsRepository.settings,
        _period,
        _referenceDate,
    ) { data, settings: UserSettings, period: Period, date: LocalDate ->
        comparisonUseCase(
            trips = data.trips,
            charges = data.charges,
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
        filteredData,
        _referenceDate,
    ) { data, date: LocalDate ->
        weeklyStatsUseCase(data.trips, data.charges, date.toReferenceInstant(zone), zone)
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
        filteredData,
        _referenceDate,
    ) { data, date: LocalDate ->
        monthlyStatsUseCase(data.trips, data.charges, date.toReferenceInstant(zone), zone)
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
        filteredData,
        _referenceDate,
    ) { data, date: LocalDate ->
        yearlyStatsUseCase(data.trips, data.charges, date.toReferenceInstant(zone), zone)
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

    val allTimeStats: StateFlow<AllTimeStats> = filteredData
        .map { data -> allTimeStatsUseCase(data.trips, data.charges) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = allTimeStatsUseCase(emptyList(), emptyList()),
        )

    val realRangeEstimate: StateFlow<RealRangeEstimate?> = combine(
        filteredData,
        settingsRepository.settings,
        telemetrySnapshot,
    ) { data, settings, snapshot ->
        estimateRealRangeUseCase(
            trips = data.trips,
            batteryCapacityKwh = settings.activeProfile.batteryCapacityKwh,
            currentBatteryPct = snapshot?.batteryPct,
            displayedRangeKm = snapshot?.rangeKm,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    val temperatureAnalysis: StateFlow<TemperatureConsumptionAnalysis> = filteredData
        .map { data -> analyzeTemperatureConsumptionUseCase(data.trips) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TemperatureConsumptionAnalysis(emptyList(), 0),
        )

    fun selectPeriod(period: Period) {
        _period.value = period
    }

    fun selectDriver(filter: DriverFilter) {
        _driverFilter.value = filter
    }

    fun selectLocation(filter: ChargeLocationFilter) {
        _locationFilter.value = filter
    }

    fun goToPreviousPeriod() = shiftReferenceDate(-1)

    fun goToNextPeriod() = shiftReferenceDate(1)

    private fun shiftReferenceDate(direction: Int) {
        val period = _period.value
        if (period == Period.TOUT) return
        _referenceDate.update { date -> shiftReferenceDate(period, date, direction) }
    }

    fun exportWorkbook() {
        viewModelScope.launch {
            val filtered = filterStatsData(
                trips.value,
                charges.value,
                _driverFilter.value,
                _locationFilter.value,
            )
            _exportEvent.emit(exportWorkbookUseCase(filtered.trips, filtered.charges))
        }
    }

}
