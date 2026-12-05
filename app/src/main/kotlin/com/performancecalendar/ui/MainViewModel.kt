package com.performancecalendar.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.performancecalendar.domain.engine.CalendarGridEngine
import com.performancecalendar.domain.engine.CsvImporter
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.engine.ImportConflictStrategy
import com.performancecalendar.domain.engine.ImportPreview
import com.performancecalendar.domain.engine.ImportResultSummary
import com.performancecalendar.domain.engine.InsightsEngine
import com.performancecalendar.domain.engine.MetricPeriodInsight
import com.performancecalendar.domain.engine.PeriodInsightsReport
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.domain.model.GraphSourceType
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.MonthGridModel
import com.performancecalendar.domain.model.SavedGraph
import com.performancecalendar.domain.model.WeekRowSummary
import com.performancecalendar.domain.repository.CalendarRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

enum class CalendarViewMode { MONTH, WEEK }

enum class AppTab(val title: String) {
    CALENDAR("Calendar"),
    METRICS("Metrics"),
    GRAPHS("Graphs"),
    SAVED("Saved")
}

data class SavedGraphItemUi(
    val savedGraph: SavedGraph,
    val series: GraphSeries,
    val sourceLabel: String
)

private data class UiControlState(
    val calendarViewMode: CalendarViewMode = CalendarViewMode.MONTH,
    val showWeekAverages: Boolean = true,
    val showMonthAverage: Boolean = true,
    val displayedYear: Int,
    val displayedMonth: Month,
    val selectedDate: LocalDate,
    val graphSourceType: GraphSourceType = GraphSourceType.DAY_RATING,
    val selectedMetricId: Long? = null,
    val graphTimeframe: GraphTimeframe = GraphTimeframe.MONTHLY,
    val graphAnchorDate: LocalDate,
    val chartStyle: ChartStyle = ChartStyle.LINE,
    val showMovingAverage: Boolean = true,
    val activeSavedGraphName: String? = null
)

data class PerformanceUiState(
    val today: LocalDate,
    val calendarViewMode: CalendarViewMode,
    val showWeekAverages: Boolean,
    val showMonthAverage: Boolean,
    val displayedYear: Int,
    val displayedMonth: Month,
    val selectedDate: LocalDate,
    val monthGrid: MonthGridModel,
    val activeWeekSummary: WeekRowSummary,
    val entriesByDate: Map<LocalDate, DayEntry>,
    val metrics: List<MetricDefinition>,
    val logsByDate: Map<LocalDate, List<MetricLog>>,
    val allLogs: List<MetricLog>,
    val graphSourceType: GraphSourceType,
    val selectedMetricId: Long?,
    val graphTimeframe: GraphTimeframe,
    val graphAnchorDate: LocalDate,
    val chartStyle: ChartStyle,
    val showMovingAverage: Boolean,
    val activeSavedGraphName: String?,
    val activeGraphSeries: GraphSeries,
    val activeGraphComparison: MetricPeriodInsight,
    val periodInsights: PeriodInsightsReport,
    val savedGraphItems: List<SavedGraphItemUi>
)

class MainViewModel(
    private val repository: CalendarRepository,
    private val todayProvider: () -> LocalDate = {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    }
) : ViewModel() {

    private val initialToday = todayProvider()

    private val controls = MutableStateFlow(
        UiControlState(
            displayedYear = initialToday.year,
            displayedMonth = initialToday.month,
            selectedDate = initialToday,
            graphAnchorDate = initialToday
        )
    )

    val uiState: StateFlow<PerformanceUiState> = combine(
        repository.observeAllDayEntries(),
        repository.observeMetrics(includeArchived = false),
        repository.observeAllMetricLogs(),
        repository.observeSavedGraphs(),
        controls
    ) { entries, metrics, logs, savedGraphs, ctrl ->
        val today = todayProvider()
        val entriesByDate = entries.associateBy { it.date }
        val logsByDate = logs.groupBy { it.date }

        val monthGrid = CalendarGridEngine.buildMonthGrid(
            year = ctrl.displayedYear,
            month = ctrl.displayedMonth,
            entriesByDate = entriesByDate
        )
        val activeWeekSummary = CalendarGridEngine.buildWeekSummary(
            anchorDate = ctrl.selectedDate,
            entriesByDate = entriesByDate
        )

        // Resolve active graph source safely in case a metric was deleted
        val resolvedMetric = if (ctrl.graphSourceType == GraphSourceType.CUSTOM_METRIC) {
            metrics.find { it.id == ctrl.selectedMetricId }
        } else {
            null
        }
        val effectiveSourceType = if (ctrl.graphSourceType == GraphSourceType.CUSTOM_METRIC && resolvedMetric == null) {
            GraphSourceType.DAY_RATING
        } else {
            ctrl.graphSourceType
        }

        val activeSeries = when (effectiveSourceType) {
            GraphSourceType.DAY_RATING -> GraphAnalyticsEngine.buildDayRatingSeries(
                timeframe = ctrl.graphTimeframe,
                anchorDate = ctrl.graphAnchorDate,
                entries = entries
            )
            GraphSourceType.CUSTOM_METRIC -> GraphAnalyticsEngine.buildMetricSeries(
                metric = resolvedMetric!!,
                timeframe = ctrl.graphTimeframe,
                anchorDate = ctrl.graphAnchorDate,
                logs = logs
            )
        }

        val activeGraphComparison = when (effectiveSourceType) {
            GraphSourceType.DAY_RATING -> InsightsEngine.buildWindowComparison(
                timeframe = ctrl.graphTimeframe,
                anchorDate = ctrl.graphAnchorDate,
                name = "Day Rating",
                unit = "/ 10",
                accentColorHex = activeSeries.accentColorHex,
                isRatingScale = true,
                metricId = null,
                allPoints = entries.filter { it.rating != null }.map { it.date to it.rating!!.toDouble() }
            )
            GraphSourceType.CUSTOM_METRIC -> {
                val metric = resolvedMetric!!
                InsightsEngine.buildWindowComparison(
                    timeframe = ctrl.graphTimeframe,
                    anchorDate = ctrl.graphAnchorDate,
                    name = metric.name,
                    unit = metric.unit,
                    accentColorHex = metric.colorHex,
                    isRatingScale = false,
                    metricId = metric.id,
                    allPoints = logs.filter { it.metricId == metric.id }.map { it.date to it.value }
                )
            }
        }

        val periodInsights = InsightsEngine.buildTimeframeInsights(
            timeframe = ctrl.graphTimeframe,
            anchorDate = ctrl.graphAnchorDate,
            entries = entries,
            metrics = metrics,
            logs = logs
        )

        val metricById = metrics.associateBy { it.id }
        val savedItems = savedGraphs.mapNotNull { saved ->
            val anchor = if (saved.isRolling) today else saved.anchorDate
            when (saved.sourceType) {
                GraphSourceType.DAY_RATING -> {
                    val series = GraphAnalyticsEngine.buildDayRatingSeries(
                        timeframe = saved.timeframe,
                        anchorDate = anchor,
                        entries = entries
                    )
                    SavedGraphItemUi(savedGraph = saved, series = series, sourceLabel = "Day Rating (1–10)")
                }
                GraphSourceType.CUSTOM_METRIC -> {
                    val metric = saved.metricId?.let { metricById[it] } ?: return@mapNotNull null
                    val series = GraphAnalyticsEngine.buildMetricSeries(
                        metric = metric,
                        timeframe = saved.timeframe,
                        anchorDate = anchor,
                        logs = logs
                    )
                    val label = if (metric.unit.isBlank()) metric.name else "${metric.name} (${metric.unit})"
                    SavedGraphItemUi(savedGraph = saved, series = series, sourceLabel = label)
                }
            }
        }

        PerformanceUiState(
            today = today,
            calendarViewMode = ctrl.calendarViewMode,
            showWeekAverages = ctrl.showWeekAverages,
            showMonthAverage = ctrl.showMonthAverage,
            displayedYear = ctrl.displayedYear,
            displayedMonth = ctrl.displayedMonth,
            selectedDate = ctrl.selectedDate,
            monthGrid = monthGrid,
            activeWeekSummary = activeWeekSummary,
            entriesByDate = entriesByDate,
            metrics = metrics,
            logsByDate = logsByDate,
            allLogs = logs,
            graphSourceType = effectiveSourceType,
            selectedMetricId = resolvedMetric?.id,
            graphTimeframe = ctrl.graphTimeframe,
            graphAnchorDate = ctrl.graphAnchorDate,
            chartStyle = ctrl.chartStyle,
            showMovingAverage = ctrl.showMovingAverage,
            activeSavedGraphName = ctrl.activeSavedGraphName,
            activeGraphSeries = activeSeries,
            activeGraphComparison = activeGraphComparison,
            periodInsights = periodInsights,
            savedGraphItems = savedItems
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = buildInitialState(initialToday)
    )

    // --- Calendar Actions ---

    fun selectDate(date: LocalDate) {
        controls.update {
            it.copy(
                selectedDate = date,
                displayedYear = date.year,
                displayedMonth = date.month
            )
        }
    }

    fun jumpToToday() {
        val today = todayProvider()
        controls.update {
            it.copy(
                selectedDate = today,
                displayedYear = today.year,
                displayedMonth = today.month
            )
        }
    }

    fun stepCalendarPeriod(delta: Int) {
        controls.update { ctrl ->
            when (ctrl.calendarViewMode) {
                CalendarViewMode.MONTH -> {
                    val (newYear, newMonth) = CalendarGridEngine.shiftMonth(ctrl.displayedYear, ctrl.displayedMonth, delta)
                    val clampedDay = ctrl.selectedDate.dayOfMonth.coerceAtMost(
                        CalendarGridEngine.daysInMonth(newYear, newMonth)
                    )
                    ctrl.copy(
                        displayedYear = newYear,
                        displayedMonth = newMonth,
                        selectedDate = LocalDate(newYear, newMonth, clampedDay)
                    )
                }
                CalendarViewMode.WEEK -> {
                    val shifted = if (delta >= 0) {
                        ctrl.selectedDate.plus(DatePeriod(days = 7 * delta))
                    } else {
                        ctrl.selectedDate.minus(DatePeriod(days = 7 * (-delta)))
                    }
                    ctrl.copy(
                        selectedDate = shifted,
                        displayedYear = shifted.year,
                        displayedMonth = shifted.month
                    )
                }
            }
        }
    }

    fun setCalendarViewMode(mode: CalendarViewMode) {
        controls.update { it.copy(calendarViewMode = mode) }
    }

    fun toggleWeekAverages() {
        controls.update { it.copy(showWeekAverages = !it.showWeekAverages) }
    }

    fun toggleMonthAverage() {
        controls.update { it.copy(showMonthAverage = !it.showMonthAverage) }
    }

    fun updateDayRating(date: LocalDate, rating: Int?) {
        val existing = uiState.value.entriesByDate[date]
        val updated = DayEntry(
            date = date,
            rating = rating,
            note = existing?.note ?: ""
        )
        viewModelScope.launch { repository.upsertDayEntry(updated) }
    }

    fun updateDayNote(date: LocalDate, note: String) {
        val existing = uiState.value.entriesByDate[date]
        val updated = DayEntry(
            date = date,
            rating = existing?.rating,
            note = note
        )
        viewModelScope.launch { repository.upsertDayEntry(updated) }
    }

    // --- Custom Metric Actions ---

    fun saveMetric(
        id: Long = 0L,
        name: String,
        unit: String,
        colorHex: Long,
        scheduledDays: Set<DayOfWeek>
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.upsertMetric(
                MetricDefinition(
                    id = id,
                    name = name.trim(),
                    unit = unit.trim(),
                    colorHex = colorHex,
                    scheduledDays = scheduledDays
                )
            )
        }
    }

    fun deleteMetric(metricId: Long) {
        viewModelScope.launch { repository.deleteMetric(metricId) }
    }

    fun saveMetricLog(metricId: Long, date: LocalDate, value: Double) {
        viewModelScope.launch {
            repository.upsertMetricLog(
                MetricLog(metricId = metricId, date = date, value = value)
            )
        }
    }

    fun deleteMetricLog(metricId: Long, date: LocalDate) {
        viewModelScope.launch { repository.deleteMetricLog(metricId, date) }
    }

    // --- Graph Builder & Saved Graphs Actions ---

    fun selectDayRatingGraph() {
        controls.update {
            it.copy(
                graphSourceType = GraphSourceType.DAY_RATING,
                selectedMetricId = null,
                activeSavedGraphName = null
            )
        }
    }

    fun selectMetricGraph(metricId: Long) {
        controls.update {
            it.copy(
                graphSourceType = GraphSourceType.CUSTOM_METRIC,
                selectedMetricId = metricId,
                activeSavedGraphName = null
            )
        }
    }

    fun openInsightInGraphs(metricId: Long?, timeframe: GraphTimeframe, anchorDate: LocalDate) {
        controls.update {
            it.copy(
                graphSourceType = if (metricId == null) GraphSourceType.DAY_RATING else GraphSourceType.CUSTOM_METRIC,
                selectedMetricId = metricId,
                graphTimeframe = timeframe,
                graphAnchorDate = anchorDate,
                activeSavedGraphName = null
            )
        }
    }

    fun setGraphTimeframe(timeframe: GraphTimeframe) {
        controls.update { it.copy(graphTimeframe = timeframe, activeSavedGraphName = null) }
    }

    fun stepGraphWindow(delta: Int) {
        controls.update {
            it.copy(
                graphAnchorDate = GraphAnalyticsEngine.stepAnchor(it.graphTimeframe, it.graphAnchorDate, delta),
                activeSavedGraphName = null
            )
        }
    }

    fun resetGraphToToday() {
        controls.update { it.copy(graphAnchorDate = todayProvider(), activeSavedGraphName = null) }
    }

    fun setChartStyle(style: ChartStyle) {
        controls.update { it.copy(chartStyle = style) }
    }

    fun toggleMovingAverage() {
        controls.update { it.copy(showMovingAverage = !it.showMovingAverage) }
    }

    fun saveCurrentGraph(name: String, isRolling: Boolean) {
        if (name.isBlank()) return
        val state = uiState.value
        val toSave = SavedGraph(
            name = name.trim(),
            sourceType = state.graphSourceType,
            metricId = if (state.graphSourceType == GraphSourceType.CUSTOM_METRIC) state.selectedMetricId else null,
            timeframe = state.graphTimeframe,
            chartStyle = state.chartStyle,
            showMovingAverage = state.showMovingAverage,
            isRolling = isRolling,
            anchorDate = state.graphAnchorDate
        )
        viewModelScope.launch {
            repository.saveGraph(toSave)
            controls.update { it.copy(activeSavedGraphName = name.trim()) }
        }
    }

    fun openSavedGraph(savedGraph: SavedGraph) {
        val anchor = if (savedGraph.isRolling) todayProvider() else savedGraph.anchorDate
        controls.update {
            it.copy(
                graphSourceType = savedGraph.sourceType,
                selectedMetricId = savedGraph.metricId,
                graphTimeframe = savedGraph.timeframe,
                graphAnchorDate = anchor,
                chartStyle = savedGraph.chartStyle,
                showMovingAverage = savedGraph.showMovingAverage,
                activeSavedGraphName = savedGraph.name
            )
        }
    }

    fun renameSavedGraph(graphId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repository.renameSavedGraph(graphId, newName.trim()) }
    }

    fun deleteSavedGraph(graphId: Long) {
        viewModelScope.launch { repository.deleteSavedGraph(graphId) }
    }

    // --- CSV Import ---

    fun prepareCsvImport(csvText: String): Result<ImportPreview> {
        val state = uiState.value
        return CsvImporter.parse(csvText).map { parsed ->
            CsvImporter.analyzeConflicts(
                parsed = parsed,
                existingEntries = state.entriesByDate.values.toList(),
                existingMetrics = state.metrics,
                existingLogs = state.allLogs
            )
        }
    }

    fun executeCsvImport(
        preview: ImportPreview,
        strategy: ImportConflictStrategy,
        onComplete: (ImportResultSummary) -> Unit
    ) {
        viewModelScope.launch {
            val summary = repository.applyCsvImport(preview.parsed, strategy)
            onComplete(summary)
        }
    }

    // --- Sample Data & Data Tools ---

    fun loadSampleData() {
        viewModelScope.launch { repository.seedSampleData(todayProvider()) }
    }

    fun clearAllData() {
        viewModelScope.launch { repository.clearAllData() }
    }

    private fun buildInitialState(today: LocalDate): PerformanceUiState {
        val emptyMonth = CalendarGridEngine.buildMonthGrid(today.year, today.month, emptyMap())
        val emptyWeek = CalendarGridEngine.buildWeekSummary(today, emptyMap())
        val emptySeries = GraphAnalyticsEngine.buildDayRatingSeries(GraphTimeframe.MONTHLY, today, emptyList())
        val emptyComparison = InsightsEngine.buildWindowComparison(
            timeframe = GraphTimeframe.MONTHLY,
            anchorDate = today,
            name = "Day Rating",
            unit = "/ 10",
            accentColorHex = emptySeries.accentColorHex,
            isRatingScale = true,
            metricId = null,
            allPoints = emptyList()
        )
        val emptyInsights = InsightsEngine.buildMonthInsights(
            year = today.year,
            month = today.month,
            entries = emptyList(),
            metrics = emptyList(),
            logs = emptyList()
        )
        return PerformanceUiState(
            today = today,
            calendarViewMode = CalendarViewMode.MONTH,
            showWeekAverages = true,
            showMonthAverage = true,
            displayedYear = today.year,
            displayedMonth = today.month,
            selectedDate = today,
            monthGrid = emptyMonth,
            activeWeekSummary = emptyWeek,
            entriesByDate = emptyMap(),
            metrics = emptyList(),
            logsByDate = emptyMap(),
            allLogs = emptyList(),
            graphSourceType = GraphSourceType.DAY_RATING,
            selectedMetricId = null,
            graphTimeframe = GraphTimeframe.MONTHLY,
            graphAnchorDate = today,
            chartStyle = ChartStyle.LINE,
            showMovingAverage = true,
            activeSavedGraphName = null,
            activeGraphSeries = emptySeries,
            activeGraphComparison = emptyComparison,
            periodInsights = emptyInsights,
            savedGraphItems = emptyList()
        )
    }

    class Factory(private val repository: CalendarRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
