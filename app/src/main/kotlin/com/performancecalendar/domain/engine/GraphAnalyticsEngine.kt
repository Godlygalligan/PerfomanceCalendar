package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.ChartPoint
import com.performancecalendar.domain.model.DateWindow
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.SeriesStats
import com.performancecalendar.domain.model.XAxisTick
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Pure Kotlin analytics engine that builds graph series across 5 timeframes:
 * Weekly (1W), Monthly (1M), 3-Monthly (3M), 6-Monthly (6M), and Yearly (1Y).
 *
 * Crucially handles *sparse metrics* (e.g., Bench Press logged only on Wednesday & Friday):
 * every recorded point is positioned at its exact calendar fraction (0f..1f) across
 * the full DateWindow so missing days never distort spacing or break line plots.
 */
object GraphAnalyticsEngine {

    private const val DAY_RATING_ACCENT = 0xFF60CDFFL

    /**
     * Computes the inclusive [DateWindow] for a given [timeframe] anchored at [anchorDate].
     * - WEEKLY: Monday..Sunday containing [anchorDate]
     * - MONTHLY: 1st..last day of [anchorDate]'s calendar month
     * - THREE_MONTHS: 3-month window ending on the end of [anchorDate]'s month (or rolling 90 days up to anchor)
     * - SIX_MONTHS: 6-month window ending on [anchorDate]
     * - YEARLY: 12-month window ending on [anchorDate]
     */
    fun resolveWindow(timeframe: GraphTimeframe, anchorDate: LocalDate): DateWindow {
        val (start, end) = when (timeframe) {
            GraphTimeframe.WEEKLY -> {
                val s = CalendarGridEngine.startOfWeek(anchorDate)
                s to s.plus(DatePeriod(days = 6))
            }
            GraphTimeframe.MONTHLY -> {
                val s = LocalDate(anchorDate.year, anchorDate.month, 1)
                val lastDay = CalendarGridEngine.daysInMonth(anchorDate.year, anchorDate.month)
                s to LocalDate(anchorDate.year, anchorDate.month, lastDay)
            }
            GraphTimeframe.THREE_MONTHS -> {
                val s = anchorDate.minus(DatePeriod(months = 3)).plus(DatePeriod(days = 1))
                s to anchorDate
            }
            GraphTimeframe.SIX_MONTHS -> {
                val s = anchorDate.minus(DatePeriod(months = 6)).plus(DatePeriod(days = 1))
                s to anchorDate
            }
            GraphTimeframe.YEARLY -> {
                val s = anchorDate.minus(DatePeriod(years = 1)).plus(DatePeriod(days = 1))
                s to anchorDate
            }
        }
        val label = when (timeframe) {
            GraphTimeframe.MONTHLY -> CalendarGridEngine.formatMonthYear(anchorDate.year, anchorDate.month)
            else -> CalendarGridEngine.formatDateRange(start, end)
        }
        return DateWindow(startDate = start, endDate = end, label = label)
    }

    /**
     * Steps [anchorDate] forward or backward by one period of [timeframe].
     */
    fun stepAnchor(timeframe: GraphTimeframe, anchorDate: LocalDate, deltaSteps: Int): LocalDate {
        return when (timeframe) {
            GraphTimeframe.WEEKLY -> anchorDate.plus(DatePeriod(days = 7 * deltaSteps))
            GraphTimeframe.MONTHLY -> anchorDate.plus(DatePeriod(months = deltaSteps))
            GraphTimeframe.THREE_MONTHS -> anchorDate.plus(DatePeriod(months = 3 * deltaSteps))
            GraphTimeframe.SIX_MONTHS -> anchorDate.plus(DatePeriod(months = 6 * deltaSteps))
            GraphTimeframe.YEARLY -> anchorDate.plus(DatePeriod(years = deltaSteps))
        }
    }

    fun buildDayRatingSeries(
        timeframe: GraphTimeframe,
        anchorDate: LocalDate,
        entries: List<DayEntry>,
        windowOverride: DateWindow? = null
    ): GraphSeries {
        val window = windowOverride ?: resolveWindow(timeframe, anchorDate)
        val filtered = entries
            .filter { it.rating != null && it.date >= window.startDate && it.date <= window.endDate }
            .sortedBy { it.date }
            .map { it.date to it.rating!!.toDouble() }

        return assembleSeries(
            title = "Day Rating",
            unit = "/ 10",
            accentColorHex = DAY_RATING_ACCENT,
            timeframe = timeframe,
            window = window,
            rawPoints = filtered,
            isRatingScale = true
        )
    }

    fun buildMetricSeries(
        metric: MetricDefinition,
        timeframe: GraphTimeframe,
        anchorDate: LocalDate,
        logs: List<MetricLog>,
        windowOverride: DateWindow? = null
    ): GraphSeries {
        val window = windowOverride ?: resolveWindow(timeframe, anchorDate)
        val filtered = logs
            .filter { it.metricId == metric.id && it.date >= window.startDate && it.date <= window.endDate }
            .sortedBy { it.date }
            .map { it.date to it.value }

        return assembleSeries(
            title = metric.name,
            unit = metric.unit,
            accentColorHex = metric.colorHex,
            timeframe = timeframe,
            window = window,
            rawPoints = filtered,
            isRatingScale = false
        )
    }

    private fun assembleSeries(
        title: String,
        unit: String,
        accentColorHex: Long,
        timeframe: GraphTimeframe,
        window: DateWindow,
        rawPoints: List<Pair<LocalDate, Double>>,
        isRatingScale: Boolean
    ): GraphSeries {
        val spanDays = window.startDate.daysUntil(window.endDate).coerceAtLeast(1)

        val chartPoints = rawPoints.map { (date, value) ->
            val offset = window.startDate.daysUntil(date).coerceIn(0, spanDays)
            val fraction = offset.toFloat() / spanDays.toFloat()
            ChartPoint(
                date = date,
                value = value,
                xFraction = fraction,
                dateLabel = CalendarGridEngine.formatShortDate(date)
            )
        }

        val movingAvg = computeMovingAverage(chartPoints, windowSize = 3)
        val stats = computeStats(chartPoints)
        val ticks = buildXAxisTicks(timeframe, window)

        return GraphSeries(
            title = title,
            unit = unit,
            accentColorHex = accentColorHex,
            timeframe = timeframe,
            window = window,
            points = chartPoints,
            movingAveragePoints = movingAvg,
            xTicks = ticks,
            stats = stats,
            isRatingScale = isRatingScale
        )
    }

    internal fun computeMovingAverage(points: List<ChartPoint>, windowSize: Int = 3): List<ChartPoint> {
        if (points.size < 2) return emptyList()
        return points.indices.map { index ->
            val from = (index - windowSize + 1).coerceAtLeast(0)
            var sum = 0.0
            for (i in from..index) sum += points[i].value
            val avg = sum / (index - from + 1)
            points[index].copy(value = avg)
        }
    }

    internal fun computeStats(points: List<ChartPoint>): SeriesStats {
        if (points.isEmpty()) {
            return SeriesStats(count = 0, average = null, min = null, max = null, latest = null, delta = null)
        }
        var sum = 0.0
        var minVal = Double.POSITIVE_INFINITY
        var maxVal = Double.NEGATIVE_INFINITY
        for (p in points) {
            sum += p.value
            if (p.value < minVal) minVal = p.value
            if (p.value > maxVal) maxVal = p.value
        }
        val first = points.first().value
        val latest = points.last().value
        val delta = if (points.size >= 2) latest - first else null
        return SeriesStats(
            count = points.size,
            average = sum / points.size,
            min = minVal,
            max = maxVal,
            latest = latest,
            delta = delta
        )
    }

    internal fun buildXAxisTicks(timeframe: GraphTimeframe, window: DateWindow): List<XAxisTick> {
        val spanDays = window.startDate.daysUntil(window.endDate).coerceAtLeast(1)
        return when (timeframe) {
            GraphTimeframe.WEEKLY -> {
                (0..6).map { i ->
                    val d = window.startDate.plus(DatePeriod(days = i))
                    XAxisTick(
                        xFraction = i.toFloat() / 6f,
                        label = CalendarGridEngine.dayOfWeekShort(d.dayOfWeek)
                    )
                }
            }
            GraphTimeframe.MONTHLY -> {
                val totalDays = spanDays + 1
                val dayMarks = listOf(1, 8, 15, 22, totalDays).distinct()
                dayMarks.map { dayNum ->
                    val d = window.startDate.plus(DatePeriod(days = dayNum - 1))
                    XAxisTick(
                        xFraction = (dayNum - 1).toFloat() / spanDays.toFloat(),
                        label = "${d.dayOfMonth}"
                    )
                }
            }
            GraphTimeframe.THREE_MONTHS,
            GraphTimeframe.SIX_MONTHS,
            GraphTimeframe.YEARLY -> {
                val tickCount = when (timeframe) {
                    GraphTimeframe.THREE_MONTHS -> 4
                    GraphTimeframe.SIX_MONTHS -> 6
                    else -> 6
                }
                (0 until tickCount).map { idx ->
                    val fraction = idx.toFloat() / (tickCount - 1).toFloat()
                    val dayOffset = (fraction * spanDays).toInt()
                    val d = window.startDate.plus(DatePeriod(days = dayOffset))
                    val label = if (timeframe == GraphTimeframe.YEARLY) {
                        CalendarGridEngine.monthShortName(d.month)
                    } else {
                        CalendarGridEngine.formatShortDate(d)
                    }
                    XAxisTick(xFraction = fraction, label = label)
                }
            }
        }
    }

    fun formatValue(value: Double, unit: String = "", isRating: Boolean = false): String {
        val formatted = if (isRating) {
            formatOneDecimal(value)
        } else if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            formatOneDecimal(value)
        }
        return if (unit.isBlank()) formatted else "$formatted $unit"
    }

    fun formatOneDecimal(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        val whole = rounded.toLong()
        val frac = kotlin.math.abs(kotlin.math.round((rounded - whole) * 10.0).toInt())
        val sign = if (rounded < 0 && whole == 0L) "-" else ""
        return "$sign$whole.$frac"
    }
}
