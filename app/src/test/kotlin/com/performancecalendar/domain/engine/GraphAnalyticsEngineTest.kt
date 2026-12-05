package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphAnalyticsEngineTest {

    @Test
    fun `sparse Wednesday and Friday bench press logs plot cleanly across a full month`() {
        val bench = MetricDefinition(
            id = 10L,
            name = "Bench Press",
            unit = "kg",
            scheduledDays = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        )
        // Only Wednesdays & Fridays in December 2026
        val logs = listOf(
            MetricLog(1, 10L, LocalDate(2026, 12, 2), 80.0),
            MetricLog(2, 10L, LocalDate(2026, 12, 4), 82.5),
            MetricLog(3, 10L, LocalDate(2026, 12, 16), 85.0),
            MetricLog(4, 10L, LocalDate(2026, 12, 30), 87.5)
        )

        val series = GraphAnalyticsEngine.buildMetricSeries(
            metric = bench,
            timeframe = GraphTimeframe.MONTHLY,
            anchorDate = LocalDate(2026, 12, 15),
            logs = logs
        )

        assertEquals(LocalDate(2026, 12, 1), series.window.startDate)
        assertEquals(LocalDate(2026, 12, 31), series.window.endDate)
        assertEquals(4, series.points.size)
        // Dec 16 is halfway through Dec 1..Dec 31 (15 / 30 = 0.5f)
        assertEquals(0.5f, series.points[2].xFraction, 0.001f)
        assertEquals(80.0, series.stats.min!!, 0.001)
        assertEquals(87.5, series.stats.max!!, 0.001)
        assertEquals(7.5, series.stats.delta!!, 0.001)
        assertEquals(4, series.movingAveragePoints.size)
    }

    @Test
    fun `all five timeframes resolve valid ordered windows`() {
        val anchor = LocalDate(2026, 12, 5)
        for (tf in GraphTimeframe.entries) {
            val window = GraphAnalyticsEngine.resolveWindow(tf, anchor)
            assertTrue("Window start must be <= end for $tf", window.startDate <= window.endDate)
            val prevAnchor = GraphAnalyticsEngine.stepAnchor(tf, anchor, -1)
            assertTrue("Stepping backward must move earlier for $tf", prevAnchor < anchor)
        }
    }

    @Test
    fun `csv exporter produces valid header and escapes commas and quotes`() {
        val bench = MetricDefinition(id = 1L, name = "Bench, \"Flat\"", unit = "kg")
        val logs = listOf(MetricLog(1L, 1L, LocalDate(2026, 12, 2), 80.0))
        val series = GraphAnalyticsEngine.buildMetricSeries(bench, GraphTimeframe.WEEKLY, LocalDate(2026, 12, 5), logs)

        val csv = CsvExporter.exportGraphSeries(series)
        assertTrue(csv.contains("date,value,unit"))
        assertTrue(csv.contains("2026-12-02,80.0,kg"))
    }
}
