package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.DateWindow
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.math.abs

enum class TrendDirection {
    UP,
    DOWN,
    STEADY,
    NEW_DATA,
    NO_CURRENT_DATA
}

data class MetricPeriodInsight(
    val metricId: Long?, // null for built-in Day Rating
    val name: String,
    val unit: String,
    val accentColorHex: Long,
    val isRatingScale: Boolean,
    val currentAverage: Double?,
    val previousAverage: Double?,
    val currentEntriesCount: Int,
    val previousEntriesCount: Int,
    /** Difference between currentAverage and previousAverage (null if either period has no data). */
    val periodDelta: Double?,
    /** Percentage change from previousAverage to currentAverage (null if previousAverage == null or 0). */
    val periodDeltaPercent: Double?,
    /** Difference from first entry to last entry within the current period (when >= 2 entries exist). */
    val withinPeriodDelta: Double?,
    val withinPeriodFirst: Double?,
    val withinPeriodLast: Double?,
    val periodBest: Double?,
    val isAllTimeHigh: Boolean,
    val direction: TrendDirection,
    val summaryText: String
)

data class PeriodInsightsReport(
    val isWeekly: Boolean,
    val periodTitle: String,
    val currentWindow: DateWindow,
    val previousWindow: DateWindow,
    val items: List<MetricPeriodInsight>,
    val increasedCount: Int,
    val decreasedCount: Int,
    val topGainer: MetricPeriodInsight?,
    val biggestDrop: MetricPeriodInsight?
) {
    val hasAnyInsights: Boolean
        get() = items.isNotEmpty()
}

/**
 * Pure Kotlin insights engine computing increases and decreases for Day Rating and all
 * custom metrics across any given Week or Month (compared against the immediately preceding
 * Week or Month, plus within-period start-to-end progression and all-time highs).
 */
object InsightsEngine {

    private const val DAY_RATING_ACCENT = 0xFF60CDFFL
    private const val STEADY_THRESHOLD_PERCENT = 0.5

    fun buildWeekInsights(
        anchorDate: LocalDate,
        entries: List<DayEntry>,
        metrics: List<MetricDefinition>,
        logs: List<MetricLog>
    ): PeriodInsightsReport {
        val currentStart = CalendarGridEngine.startOfWeek(anchorDate)
        val currentEnd = currentStart.plus(DatePeriod(days = 6))
        val prevStart = currentStart.minus(DatePeriod(days = 7))
        val prevEnd = currentStart.minus(DatePeriod(days = 1))

        val currentWindow = DateWindow(
            startDate = currentStart,
            endDate = currentEnd,
            label = CalendarGridEngine.formatDateRange(currentStart, currentEnd)
        )
        val previousWindow = DateWindow(
            startDate = prevStart,
            endDate = prevEnd,
            label = CalendarGridEngine.formatDateRange(prevStart, prevEnd)
        )
        return buildReport(
            isWeekly = true,
            periodTitle = "Week Insights",
            prevNoun = "last week",
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            entries = entries,
            metrics = metrics,
            logs = logs
        )
    }

    fun buildMonthInsights(
        year: Int,
        month: Month,
        entries: List<DayEntry>,
        metrics: List<MetricDefinition>,
        logs: List<MetricLog>
    ): PeriodInsightsReport {
        val currentStart = LocalDate(year, month, 1)
        val currentEnd = LocalDate(year, month, CalendarGridEngine.daysInMonth(year, month))

        val (prevYear, prevMonth) = CalendarGridEngine.shiftMonth(year, month, -1)
        val prevStart = LocalDate(prevYear, prevMonth, 1)
        val prevEnd = LocalDate(prevYear, prevMonth, CalendarGridEngine.daysInMonth(prevYear, prevMonth))

        val currentWindow = DateWindow(
            startDate = currentStart,
            endDate = currentEnd,
            label = CalendarGridEngine.formatMonthYear(year, month)
        )
        val previousWindow = DateWindow(
            startDate = prevStart,
            endDate = prevEnd,
            label = CalendarGridEngine.formatMonthYear(prevYear, prevMonth)
        )
        return buildReport(
            isWeekly = false,
            periodTitle = "Month Insights",
            prevNoun = "last month",
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            entries = entries,
            metrics = metrics,
            logs = logs
        )
    }

    fun buildTimeframeInsights(
        timeframe: GraphTimeframe,
        anchorDate: LocalDate,
        entries: List<DayEntry>,
        metrics: List<MetricDefinition>,
        logs: List<MetricLog>
    ): PeriodInsightsReport {
        return when (timeframe) {
            GraphTimeframe.WEEKLY -> buildWeekInsights(anchorDate, entries, metrics, logs)
            GraphTimeframe.MONTHLY -> buildMonthInsights(anchorDate.year, anchorDate.month, entries, metrics, logs)
            else -> {
                val currentWindow = GraphAnalyticsEngine.resolveWindow(timeframe, anchorDate)
                val prevAnchor = GraphAnalyticsEngine.stepAnchor(timeframe, anchorDate, -1)
                val previousWindow = GraphAnalyticsEngine.resolveWindow(timeframe, prevAnchor)
                val (title, noun) = when (timeframe) {
                    GraphTimeframe.THREE_MONTHS -> "3-Month Insights" to "prev 3M"
                    GraphTimeframe.SIX_MONTHS -> "6-Month Insights" to "prev 6M"
                    GraphTimeframe.YEARLY -> "Yearly Insights" to "prev year"
                    GraphTimeframe.WEEKLY -> "Week Insights" to "last week"
                    GraphTimeframe.MONTHLY -> "Month Insights" to "last month"
                }
                buildReport(
                    isWeekly = false,
                    periodTitle = title,
                    prevNoun = noun,
                    currentWindow = currentWindow,
                    previousWindow = previousWindow,
                    entries = entries,
                    metrics = metrics,
                    logs = logs
                )
            }
        }
    }

    /**
     * Computes a single period-over-period comparison for the active graph timeframe
     * (e.g., comparing the currently displayed 1W/1M/3M/6M/1Y window against the prior window).
     */
    fun buildWindowComparison(
        timeframe: GraphTimeframe,
        anchorDate: LocalDate,
        name: String,
        unit: String,
        accentColorHex: Long,
        isRatingScale: Boolean,
        metricId: Long?,
        allPoints: List<Pair<LocalDate, Double>>
    ): MetricPeriodInsight {
        val currentWindow = GraphAnalyticsEngine.resolveWindow(timeframe, anchorDate)
        val prevAnchor = GraphAnalyticsEngine.stepAnchor(timeframe, anchorDate, -1)
        val previousWindow = GraphAnalyticsEngine.resolveWindow(timeframe, prevAnchor)
        val periodNoun = when (timeframe) {
            GraphTimeframe.WEEKLY -> "prev week"
            GraphTimeframe.MONTHLY -> "prev month"
            GraphTimeframe.THREE_MONTHS -> "prev 3M"
            GraphTimeframe.SIX_MONTHS -> "prev 6M"
            GraphTimeframe.YEARLY -> "prev year"
        }
        return evaluateSeriesInsight(
            metricId = metricId,
            name = name,
            unit = unit,
            accentColorHex = accentColorHex,
            isRatingScale = isRatingScale,
            allPoints = allPoints,
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            prevPeriodLabel = periodNoun
        )
    }

    private fun buildReport(
        isWeekly: Boolean,
        periodTitle: String,
        prevNoun: String,
        currentWindow: DateWindow,
        previousWindow: DateWindow,
        entries: List<DayEntry>,
        metrics: List<MetricDefinition>,
        logs: List<MetricLog>
    ): PeriodInsightsReport {
        val items = mutableListOf<MetricPeriodInsight>()

        // 1. Built-in Day Rating insight
        val ratingPoints = entries
            .filter { it.rating != null }
            .map { it.date to it.rating!!.toDouble() }
        val ratingInsight = evaluateSeriesInsight(
            metricId = null,
            name = "Day Rating",
            unit = "/ 10",
            accentColorHex = DAY_RATING_ACCENT,
            isRatingScale = true,
            allPoints = ratingPoints,
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            prevPeriodLabel = prevNoun
        )
        if (ratingInsight.currentEntriesCount > 0 || ratingInsight.previousEntriesCount > 0) {
            items.add(ratingInsight)
        }

        // 2. Each custom metric insight
        val logsByMetric = logs.groupBy { it.metricId }
        for (metric in metrics) {
            val pts = logsByMetric[metric.id].orEmpty().map { it.date to it.value }
            val insight = evaluateSeriesInsight(
                metricId = metric.id,
                name = metric.name,
                unit = metric.unit,
                accentColorHex = metric.colorHex,
                isRatingScale = false,
                allPoints = pts,
                currentWindow = currentWindow,
                previousWindow = previousWindow,
                prevPeriodLabel = prevNoun
            )
            if (insight.currentEntriesCount > 0 || insight.previousEntriesCount > 0) {
                items.add(insight)
            }
        }

        // Sort: biggest changes first (UP/DOWN by |deltaPercent|), then NEW_DATA, STEADY, NO_CURRENT_DATA
        val sorted = items.sortedWith(
            compareBy<MetricPeriodInsight> { priorityOrder(it.direction) }
                .thenByDescending { abs(it.periodDeltaPercent ?: it.withinPeriodDelta ?: 0.0) }
        )

        val increased = sorted.filter { it.direction == TrendDirection.UP }
        val decreased = sorted.filter { it.direction == TrendDirection.DOWN }

        val topGainer = increased.maxByOrNull { it.periodDeltaPercent ?: it.withinPeriodDelta ?: 0.0 }
        val biggestDrop = decreased.minByOrNull { it.periodDeltaPercent ?: it.withinPeriodDelta ?: 0.0 }

        return PeriodInsightsReport(
            isWeekly = isWeekly,
            periodTitle = periodTitle,
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            items = sorted,
            increasedCount = increased.size,
            decreasedCount = decreased.size,
            topGainer = topGainer,
            biggestDrop = biggestDrop
        )
    }

    private fun evaluateSeriesInsight(
        metricId: Long?,
        name: String,
        unit: String,
        accentColorHex: Long,
        isRatingScale: Boolean,
        allPoints: List<Pair<LocalDate, Double>>,
        currentWindow: DateWindow,
        previousWindow: DateWindow,
        prevPeriodLabel: String
    ): MetricPeriodInsight {
        val currentPts = allPoints
            .filter { it.first >= currentWindow.startDate && it.first <= currentWindow.endDate }
            .sortedBy { it.first }
        val prevPts = allPoints
            .filter { it.first >= previousWindow.startDate && it.first <= previousWindow.endDate }
            .sortedBy { it.first }

        val currentAvg = if (currentPts.isEmpty()) null else currentPts.map { it.second }.average()
        val prevAvg = if (prevPts.isEmpty()) null else prevPts.map { it.second }.average()

        val periodDelta = if (currentAvg != null && prevAvg != null) currentAvg - prevAvg else null
        val periodDeltaPct = if (periodDelta != null && prevAvg != null && abs(prevAvg) > 1e-9) {
            (periodDelta / abs(prevAvg)) * 100.0
        } else {
            null
        }

        val withinFirst = currentPts.firstOrNull()?.second
        val withinLast = currentPts.lastOrNull()?.second
        val withinDelta = if (currentPts.size >= 2 && withinFirst != null && withinLast != null) {
            withinLast - withinFirst
        } else {
            null
        }

        val periodBest = currentPts.maxOfOrNull { it.second }
        val priorAllTimeBest = allPoints
            .filter { it.first < currentWindow.startDate }
            .maxOfOrNull { it.second }
        val isAllTimeHigh = !isRatingScale &&
            periodBest != null &&
            priorAllTimeBest != null &&
            periodBest > priorAllTimeBest

        val direction = when {
            currentPts.isEmpty() -> TrendDirection.NO_CURRENT_DATA
            periodDelta != null -> {
                val pct = periodDeltaPct
                when {
                    pct != null && abs(pct) < STEADY_THRESHOLD_PERCENT -> TrendDirection.STEADY
                    abs(periodDelta) < 0.05 -> TrendDirection.STEADY
                    periodDelta > 0 -> TrendDirection.UP
                    else -> TrendDirection.DOWN
                }
            }
            withinDelta != null -> {
                when {
                    abs(withinDelta) < 0.05 -> TrendDirection.STEADY
                    withinDelta > 0 -> TrendDirection.UP
                    else -> TrendDirection.DOWN
                }
            }
            else -> TrendDirection.NEW_DATA
        }

        val summary = buildSummaryText(
            direction = direction,
            unit = unit,
            isRatingScale = isRatingScale,
            periodDelta = periodDelta,
            periodDeltaPct = periodDeltaPct,
            withinDelta = withinDelta,
            withinFirst = withinFirst,
            withinLast = withinLast,
            periodBest = periodBest,
            isAllTimeHigh = isAllTimeHigh,
            prevPeriodLabel = prevPeriodLabel,
            currentEntries = currentPts.size,
            prevEntries = prevPts.size
        )

        return MetricPeriodInsight(
            metricId = metricId,
            name = name,
            unit = unit,
            accentColorHex = accentColorHex,
            isRatingScale = isRatingScale,
            currentAverage = currentAvg,
            previousAverage = prevAvg,
            currentEntriesCount = currentPts.size,
            previousEntriesCount = prevPts.size,
            periodDelta = periodDelta,
            periodDeltaPercent = periodDeltaPct,
            withinPeriodDelta = withinDelta,
            withinPeriodFirst = withinFirst,
            withinPeriodLast = withinLast,
            periodBest = periodBest,
            isAllTimeHigh = isAllTimeHigh,
            direction = direction,
            summaryText = summary
        )
    }

    private fun buildSummaryText(
        direction: TrendDirection,
        unit: String,
        isRatingScale: Boolean,
        periodDelta: Double?,
        periodDeltaPct: Double?,
        withinDelta: Double?,
        withinFirst: Double?,
        withinLast: Double?,
        periodBest: Double?,
        isAllTimeHigh: Boolean,
        prevPeriodLabel: String,
        currentEntries: Int,
        prevEntries: Int
    ): String {
        val base = when {
            currentEntries == 0 && prevEntries > 0 ->
                "Not logged yet ($prevEntries ${if (prevEntries == 1) "entry" else "entries"} $prevPeriodLabel)"
            periodDelta != null -> {
                val sign = if (periodDelta > 0) "+" else ""
                val deltaStr = "$sign${GraphAnalyticsEngine.formatValue(periodDelta, unit, isRatingScale)}"
                val pctStr = periodDeltaPct?.let {
                    val pSign = if (it > 0) "+" else ""
                    " ($pSign${GraphAnalyticsEngine.formatOneDecimal(it)}%)"
                } ?: ""
                when (direction) {
                    TrendDirection.UP -> "Up $deltaStr$pctStr vs $prevPeriodLabel"
                    TrendDirection.DOWN -> "Down $deltaStr$pctStr vs $prevPeriodLabel"
                    else -> "Steady vs $prevPeriodLabel"
                }
            }
            withinDelta != null && withinFirst != null && withinLast != null -> {
                val fromStr = GraphAnalyticsEngine.formatValue(withinFirst, isRating = isRatingScale)
                val toStr = GraphAnalyticsEngine.formatValue(withinLast, unit, isRatingScale)
                val sign = if (withinDelta > 0) "+" else ""
                val dStr = "$sign${GraphAnalyticsEngine.formatValue(withinDelta, unit, isRatingScale)}"
                "$fromStr → $toStr ($dStr in period)"
            }
            else -> "First period with data ($currentEntries ${if (currentEntries == 1) "entry" else "entries"})"
        }

        return if (isAllTimeHigh && periodBest != null) {
            "$base · New PR ${GraphAnalyticsEngine.formatValue(periodBest, unit)}!"
        } else {
            base
        }
    }

    private fun priorityOrder(direction: TrendDirection): Int = when (direction) {
        TrendDirection.UP -> 0
        TrendDirection.DOWN -> 1
        TrendDirection.NEW_DATA -> 2
        TrendDirection.STEADY -> 3
        TrendDirection.NO_CURRENT_DATA -> 4
    }
}
