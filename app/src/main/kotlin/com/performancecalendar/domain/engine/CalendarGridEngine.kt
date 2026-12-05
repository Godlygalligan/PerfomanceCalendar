package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.MonthGridModel
import com.performancecalendar.domain.model.WeekRowSummary
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Pure Kotlin calendar grid and date-formatting engine using `kotlinx-datetime`.
 * Computes Monday-first calendar weeks, per-week rating averages, and per-month averages.
 */
object CalendarGridEngine {

    val WEEK_DAYS_ORDERED: List<DayOfWeek> = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY
    )

    fun startOfWeek(date: LocalDate): LocalDate {
        val offsetFromMonday = date.dayOfWeek.isoDayNumber - 1
        return date.minus(DatePeriod(days = offsetFromMonday))
    }

    fun endOfWeek(date: LocalDate): LocalDate {
        return startOfWeek(date).plus(DatePeriod(days = 6))
    }

    fun daysInMonth(year: Int, month: Month): Int {
        val firstOfMonth = LocalDate(year, month, 1)
        val firstOfNext = firstOfMonth.plus(DatePeriod(months = 1))
        val lastOfMonth = firstOfNext.minus(DatePeriod(days = 1))
        return lastOfMonth.dayOfMonth
    }

    fun buildWeekSummary(
        anchorDate: LocalDate,
        entriesByDate: Map<LocalDate, DayEntry>
    ): WeekRowSummary {
        val start = startOfWeek(anchorDate)
        val days = (0..6).map { start.plus(DatePeriod(days = it)) }
        val ratings = days.mapNotNull { entriesByDate[it]?.rating }
        return WeekRowSummary(
            weekStartDate = days.first(),
            weekEndDate = days.last(),
            days = days,
            averageRating = RatingColorEngine.averageRating(ratings),
            ratedDaysCount = ratings.size
        )
    }

    /**
     * Generates a full month grid (5 or 6 Monday..Sunday rows), computing:
     * - Each week's average rating across its 7 days
     * - The month's overall average rating across rated days belonging to [month]
     */
    fun buildMonthGrid(
        year: Int,
        month: Month,
        entriesByDate: Map<LocalDate, DayEntry>
    ): MonthGridModel {
        val firstOfMonth = LocalDate(year, month, 1)
        val totalDays = daysInMonth(year, month)
        val lastOfMonth = LocalDate(year, month, totalDays)

        val gridStart = startOfWeek(firstOfMonth)
        val gridEnd = endOfWeek(lastOfMonth)

        val weeks = mutableListOf<WeekRowSummary>()
        var cursor = gridStart
        while (cursor <= gridEnd) {
            val weekDays = (0..6).map { cursor.plus(DatePeriod(days = it)) }
            val weekRatings = weekDays.mapNotNull { entriesByDate[it]?.rating }
            weeks.add(
                WeekRowSummary(
                    weekStartDate = weekDays.first(),
                    weekEndDate = weekDays.last(),
                    days = weekDays,
                    averageRating = RatingColorEngine.averageRating(weekRatings),
                    ratedDaysCount = weekRatings.size
                )
            )
            cursor = cursor.plus(DatePeriod(days = 7))
        }

        val monthRatings = (1..totalDays).mapNotNull { day ->
            entriesByDate[LocalDate(year, month, day)]?.rating
        }

        return MonthGridModel(
            year = year,
            month = month,
            weeks = weeks,
            monthAverageRating = RatingColorEngine.averageRating(monthRatings),
            ratedDaysCount = monthRatings.size
        )
    }

    fun shiftMonth(year: Int, month: Month, deltaMonths: Int): Pair<Int, Month> {
        val shifted = LocalDate(year, month, 1).plus(DatePeriod(months = deltaMonths))
        return shifted.year to shifted.month
    }

    fun dayOfWeekShort(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Mon"
        DayOfWeek.TUESDAY -> "Tue"
        DayOfWeek.WEDNESDAY -> "Wed"
        DayOfWeek.THURSDAY -> "Thu"
        DayOfWeek.FRIDAY -> "Fri"
        DayOfWeek.SATURDAY -> "Sat"
        DayOfWeek.SUNDAY -> "Sun"
    }

    fun dayOfWeekInitial(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "M"
        DayOfWeek.TUESDAY -> "T"
        DayOfWeek.WEDNESDAY -> "W"
        DayOfWeek.THURSDAY -> "T"
        DayOfWeek.FRIDAY -> "F"
        DayOfWeek.SATURDAY -> "S"
        DayOfWeek.SUNDAY -> "S"
    }

    fun monthShortName(month: Month): String = when (month) {
        Month.JANUARY -> "Jan"
        Month.FEBRUARY -> "Feb"
        Month.MARCH -> "Mar"
        Month.APRIL -> "Apr"
        Month.MAY -> "May"
        Month.JUNE -> "Jun"
        Month.JULY -> "Jul"
        Month.AUGUST -> "Aug"
        Month.SEPTEMBER -> "Sep"
        Month.OCTOBER -> "Oct"
        Month.NOVEMBER -> "Nov"
        Month.DECEMBER -> "Dec"
    }

    fun monthFullName(month: Month): String = when (month) {
        Month.JANUARY -> "January"
        Month.FEBRUARY -> "February"
        Month.MARCH -> "March"
        Month.APRIL -> "April"
        Month.MAY -> "May"
        Month.JUNE -> "June"
        Month.JULY -> "July"
        Month.AUGUST -> "August"
        Month.SEPTEMBER -> "September"
        Month.OCTOBER -> "October"
        Month.NOVEMBER -> "November"
        Month.DECEMBER -> "December"
    }

    fun formatMonthYear(year: Int, month: Month): String = "${monthFullName(month)} $year"

    fun formatShortDate(date: LocalDate): String =
        "${monthShortName(date.month)} ${date.dayOfMonth}"

    fun formatFullDate(date: LocalDate): String =
        "${dayOfWeekShort(date.dayOfWeek)}, ${monthShortName(date.month)} ${date.dayOfMonth}, ${date.year}"

    fun formatDateRange(start: LocalDate, end: LocalDate): String {
        return if (start.year == end.year) {
            "${formatShortDate(start)} – ${formatShortDate(end)}, ${end.year}"
        } else {
            "${formatShortDate(start)}, ${start.year} – ${formatShortDate(end)}, ${end.year}"
        }
    }
}
