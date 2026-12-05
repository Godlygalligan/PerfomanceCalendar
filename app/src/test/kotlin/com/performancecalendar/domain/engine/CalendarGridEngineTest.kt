package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.DayEntry
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CalendarGridEngineTest {

    @Test
    fun `daysInMonth handles leap and non-leap February`() {
        assertEquals(29, CalendarGridEngine.daysInMonth(2024, Month.FEBRUARY))
        assertEquals(28, CalendarGridEngine.daysInMonth(2026, Month.FEBRUARY))
        assertEquals(31, CalendarGridEngine.daysInMonth(2026, Month.DECEMBER))
    }

    @Test
    fun `buildMonthGrid produces Monday-first weeks and isolates month average from padding days`() {
        // Dec 1, 2026 is a Tuesday, so Mon Nov 30, 2026 is in the first week row as a padding day
        val entries = mapOf(
            LocalDate(2026, 11, 30) to DayEntry(LocalDate(2026, 11, 30), rating = 2),
            LocalDate(2026, 12, 1) to DayEntry(LocalDate(2026, 12, 1), rating = 8),
            LocalDate(2026, 12, 2) to DayEntry(LocalDate(2026, 12, 2), rating = 10)
        )

        val grid = CalendarGridEngine.buildMonthGrid(2026, Month.DECEMBER, entries)

        assertEquals(DayOfWeek.MONDAY, grid.weeks.first().days.first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, grid.weeks.first().days.last().dayOfWeek)

        // First week includes Nov 30 (2), Dec 1 (8), Dec 2 (10) -> week avg = 20 / 3 = 6.6667
        assertNotNull(grid.weeks.first().averageRating)
        assertEquals(20.0 / 3.0, grid.weeks.first().averageRating!!, 0.001)

        // Month average ONLY includes December days: (8 + 10) / 2 = 9.0
        assertEquals(2, grid.ratedDaysCount)
        assertEquals(9.0, grid.monthAverageRating!!, 0.001)
    }
}
