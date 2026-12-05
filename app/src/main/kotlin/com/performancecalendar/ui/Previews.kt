package com.performancecalendar.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.performancecalendar.domain.engine.CalendarGridEngine
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.engine.InsightsEngine
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphSourceType
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.SavedGraph
import com.performancecalendar.ui.screens.CalendarTabScreen
import com.performancecalendar.ui.screens.GraphsTabScreen
import com.performancecalendar.ui.theme.PerformanceCalendarTheme
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

private fun previewState(): PerformanceUiState {
    val today = LocalDate(2026, 12, 5)
    val bench = MetricDefinition(
        id = 1L,
        name = "Bench Press",
        unit = "kg",
        colorHex = 0xFF60CDFF,
        scheduledDays = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
    )
    val entries = listOf(
        DayEntry(LocalDate(2026, 12, 1), rating = 4, note = "Slow start to the month"),
        DayEntry(LocalDate(2026, 12, 2), rating = 7, note = "Strong bench session"),
        DayEntry(LocalDate(2026, 12, 3), rating = 8, note = "Focused deep work"),
        DayEntry(LocalDate(2026, 12, 4), rating = 9, note = "Hit PR on Friday bench"),
        DayEntry(LocalDate(2026, 12, 5), rating = 10, note = "Great recovery & energy")
    )
    val logs = listOf(
        MetricLog(1L, 1L, LocalDate(2026, 11, 18), 75.0),
        MetricLog(2L, 1L, LocalDate(2026, 11, 20), 77.5),
        MetricLog(3L, 1L, LocalDate(2026, 11, 25), 77.5),
        MetricLog(4L, 1L, LocalDate(2026, 11, 27), 80.0),
        MetricLog(5L, 1L, LocalDate(2026, 12, 2), 80.0),
        MetricLog(6L, 1L, LocalDate(2026, 12, 4), 82.5)
    )
    val entriesByDate = entries.associateBy { it.date }
    val monthGrid = CalendarGridEngine.buildMonthGrid(2026, today.month, entriesByDate)
    val weekSummary = CalendarGridEngine.buildWeekSummary(today, entriesByDate)
    val series = GraphAnalyticsEngine.buildMetricSeries(
        metric = bench,
        timeframe = GraphTimeframe.MONTHLY,
        anchorDate = today,
        logs = logs
    )
    val comparison = InsightsEngine.buildWindowComparison(
        timeframe = GraphTimeframe.MONTHLY,
        anchorDate = today,
        name = bench.name,
        unit = bench.unit,
        accentColorHex = bench.colorHex,
        isRatingScale = false,
        metricId = bench.id,
        allPoints = logs.map { it.date to it.value }
    )
    val insights = InsightsEngine.buildMonthInsights(
        year = 2026,
        month = today.month,
        entries = entries,
        metrics = listOf(bench),
        logs = logs
    )
    val saved = SavedGraph(
        id = 1L,
        name = "Bench Press – Monthly",
        sourceType = GraphSourceType.CUSTOM_METRIC,
        metricId = 1L,
        timeframe = GraphTimeframe.MONTHLY,
        anchorDate = today.minus(DatePeriod(days = 0))
    )
    return PerformanceUiState(
        today = today,
        calendarViewMode = CalendarViewMode.MONTH,
        showWeekAverages = true,
        showMonthAverage = true,
        displayedYear = 2026,
        displayedMonth = today.month,
        selectedDate = today,
        monthGrid = monthGrid,
        activeWeekSummary = weekSummary,
        entriesByDate = entriesByDate,
        metrics = listOf(bench),
        logsByDate = logs.groupBy { it.date },
        allLogs = logs,
        graphSourceType = GraphSourceType.CUSTOM_METRIC,
        selectedMetricId = 1L,
        graphTimeframe = GraphTimeframe.MONTHLY,
        graphAnchorDate = today,
        chartStyle = ChartStyle.LINE,
        showMovingAverage = true,
        activeSavedGraphName = null,
        activeGraphSeries = series,
        activeGraphComparison = comparison,
        periodInsights = insights,
        savedGraphItems = listOf(SavedGraphItemUi(saved, series, "Bench Press (kg)"))
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF191919, widthDp = 390, heightDp = 820)
@Composable
fun CalendarTabPreview() {
    PerformanceCalendarTheme {
        CalendarTabScreen(
            state = previewState(),
            onSelectDate = {},
            onJumpToToday = {},
            onStepPeriod = {},
            onSetViewMode = {},
            onToggleWeekAverages = {},
            onToggleMonthAverage = {},
            onRateDay = { _, _ -> },
            onSaveNote = { _, _ -> },
            onSaveMetricLog = { _, _, _ -> },
            onDeleteMetricLog = { _, _ -> },
            onOpenMetricGraph = {},
            onGoToMetricsTab = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF191919, widthDp = 390, heightDp = 820)
@Composable
fun GraphsTabPreview() {
    PerformanceCalendarTheme {
        GraphsTabScreen(
            state = previewState(),
            onSelectDayRating = {},
            onSelectMetric = {},
            onSelectTimeframe = {},
            onStepWindow = {},
            onResetToToday = {},
            onSelectChartStyle = {},
            onToggleMovingAverage = {},
            onSaveGraph = { _, _ -> },
            onExportPng = { _, _, _ -> },
            onExportCsv = {}
        )
    }
}
