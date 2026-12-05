package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsEngineTest {

    @Test
    fun `month insights detect increases, decreases, and all-time PR accurately`() {
        val bench = MetricDefinition(id = 1L, name = "Bench Press", unit = "kg")
        val sleep = MetricDefinition(id = 2L, name = "Sleep", unit = "hrs")

        val entries = listOf(
            DayEntry(LocalDate(2026, 11, 10), rating = 6),
            DayEntry(LocalDate(2026, 12, 2), rating = 8)
        )
        val logs = listOf(
            // November: Bench avg 80.0, Sleep avg 8.0
            MetricLog(1, 1L, LocalDate(2026, 11, 11), 80.0),
            MetricLog(2, 1L, LocalDate(2026, 11, 18), 80.0),
            MetricLog(3, 2L, LocalDate(2026, 11, 12), 8.0),
            // December: Bench avg 85.0 (+5.0 kg, +6.25%, PR=87.5), Sleep avg 6.8 (-1.2 hrs, -15%)
            MetricLog(4, 1L, LocalDate(2026, 12, 2), 82.5),
            MetricLog(5, 1L, LocalDate(2026, 12, 4), 87.5),
            MetricLog(6, 2L, LocalDate(2026, 12, 3), 6.8)
        )

        val report = InsightsEngine.buildMonthInsights(
            year = 2026,
            month = Month.DECEMBER,
            entries = entries,
            metrics = listOf(bench, sleep),
            logs = logs
        )

        assertFalse(report.isWeekly)
        assertEquals(2, report.increasedCount) // Day Rating (+33.3%) and Bench Press (+6.25%)
        assertEquals(1, report.decreasedCount) // Sleep (-15%)

        val benchInsight = report.items.first { it.metricId == 1L }
        assertEquals(TrendDirection.UP, benchInsight.direction)
        assertEquals(5.0, benchInsight.periodDelta!!, 0.001)
        assertEquals(6.25, benchInsight.periodDeltaPercent!!, 0.01)
        assertTrue(benchInsight.isAllTimeHigh)
        assertTrue(benchInsight.summaryText.contains("PR"))

        val sleepInsight = report.items.first { it.metricId == 2L }
        assertEquals(TrendDirection.DOWN, sleepInsight.direction)
        assertEquals(-1.2, sleepInsight.periodDelta!!, 0.001)
        assertEquals(-15.0, sleepInsight.periodDeltaPercent!!, 0.01)
        assertEquals(sleepInsight.metricId, report.biggestDrop?.metricId)
    }

    @Test
    fun `week insights fall back to within-period change when previous week has no data`() {
        val bench = MetricDefinition(id = 1L, name = "Bench Press", unit = "kg")
        // Mon Nov 30 .. Sun Dec 6, 2026 -> Wed Dec 2 (80kg) & Fri Dec 4 (85kg)
        val logs = listOf(
            MetricLog(1, 1L, LocalDate(2026, 12, 2), 80.0),
            MetricLog(2, 1L, LocalDate(2026, 12, 4), 85.0)
        )

        val report = InsightsEngine.buildWeekInsights(
            anchorDate = LocalDate(2026, 12, 5),
            entries = emptyList(),
            metrics = listOf(bench),
            logs = logs
        )

        assertTrue(report.isWeekly)
        assertEquals(1, report.items.size)
        val benchInsight = report.items.first()
        assertEquals(TrendDirection.UP, benchInsight.direction)
        assertNotNull(benchInsight.withinPeriodDelta)
        assertEquals(5.0, benchInsight.withinPeriodDelta!!, 0.001)
        assertTrue(benchInsight.summaryText.contains("in period"))
    }
}
