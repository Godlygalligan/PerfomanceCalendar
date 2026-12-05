package com.performancecalendar.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

/**
 * Pure Kotlin domain models with zero Android dependencies so this entire package
 * can be moved directly into a Kotlin/Compose Multiplatform `commonMain` module
 * when expanding to Desktop and Web targets.
 */

data class DayEntry(
    val date: LocalDate,
    val rating: Int? = null, // 1..10 inclusive, null if unrated
    val note: String = "",
    val updatedAtEpochMillis: Long = 0L
) {
    init {
        if (rating != null) {
            require(rating in 1..10) { "Day rating must be between 1 and 10, got $rating" }
        }
    }

    val hasContent: Boolean
        get() = rating != null || note.isNotBlank()
}

data class MetricDefinition(
    val id: Long = 0L,
    val name: String,
    val unit: String = "",
    val colorHex: Long = DEFAULT_METRIC_COLORS.first(),
    val scheduledDays: Set<DayOfWeek> = emptySet(),
    val createdAtEpochMillis: Long = 0L,
    val archived: Boolean = false
) {
    fun isScheduledOn(dayOfWeek: DayOfWeek): Boolean = dayOfWeek in scheduledDays

    companion object {
        val DEFAULT_METRIC_COLORS: List<Long> = listOf(
            0xFF60CDFF, // Fluent Sky Blue
            0xFF4CC2FF, // Electric Cyan
            0xFF6CCB5F, // Mint Green
            0xFFFCE100, // Vivid Gold
            0xFFFF9944, // Warm Amber
            0xFFFF6B8A, // Coral Rose
            0xFFB48CFF, // Soft Violet
            0xFF2DD4BF  // Teal
        )
    }
}

data class MetricLog(
    val id: Long = 0L,
    val metricId: Long,
    val date: LocalDate,
    val value: Double,
    val note: String = "",
    val updatedAtEpochMillis: Long = 0L
)

enum class GraphTimeframe(val shortLabel: String, val displayName: String) {
    WEEKLY("1W", "Weekly"),
    MONTHLY("1M", "Monthly"),
    THREE_MONTHS("3M", "3 Months"),
    SIX_MONTHS("6M", "6 Months"),
    YEARLY("1Y", "Yearly")
}

enum class GraphSourceType {
    DAY_RATING,
    CUSTOM_METRIC
}

enum class ChartStyle(val displayName: String) {
    LINE("Line"),
    BAR("Bar")
}

data class SavedGraph(
    val id: Long = 0L,
    val name: String,
    val sourceType: GraphSourceType,
    val metricId: Long? = null,
    val timeframe: GraphTimeframe,
    val chartStyle: ChartStyle = ChartStyle.LINE,
    val showMovingAverage: Boolean = false,
    val isRolling: Boolean = true,
    val anchorDate: LocalDate,
    val createdAtEpochMillis: Long = 0L
)

data class DateWindow(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val label: String
)

data class ChartPoint(
    val date: LocalDate,
    val value: Double,
    val xFraction: Float, // 0f..1f position across DateWindow
    val dateLabel: String
)

data class XAxisTick(
    val xFraction: Float,
    val label: String
)

data class SeriesStats(
    val count: Int,
    val average: Double?,
    val min: Double?,
    val max: Double?,
    val latest: Double?,
    val delta: Double?
)

data class GraphSeries(
    val title: String,
    val unit: String,
    val accentColorHex: Long,
    val timeframe: GraphTimeframe,
    val window: DateWindow,
    val points: List<ChartPoint>,
    val movingAveragePoints: List<ChartPoint>,
    val xTicks: List<XAxisTick>,
    val stats: SeriesStats,
    val isRatingScale: Boolean
)

data class WeekRowSummary(
    val weekStartDate: LocalDate,
    val weekEndDate: LocalDate,
    val days: List<LocalDate>,
    val averageRating: Double?,
    val ratedDaysCount: Int
)

data class MonthGridModel(
    val year: Int,
    val month: Month,
    val weeks: List<WeekRowSummary>,
    val monthAverageRating: Double?,
    val ratedDaysCount: Int
)
