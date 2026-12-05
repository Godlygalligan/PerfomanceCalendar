package com.performancecalendar.domain.engine

import com.performancecalendar.data.repository.InMemoryCalendarRepository
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CsvImporterTest {

    @Test
    fun `round-trips full backup CSV including commas, quotes, multiline notes, and multiple metrics per day`() {
        val d1 = LocalDate(2026, 12, 2)
        val d2 = LocalDate(2026, 12, 4)
        val d3 = LocalDate(2026, 12, 5)

        val entries = listOf(
            DayEntry(date = d1, rating = 9, note = "Hit \"PR\", felt great!\nNext line note"),
            DayEntry(date = d2, rating = null, note = "Note-only day with no rating")
        )
        val metrics = listOf(
            MetricDefinition(id = 1L, name = "Bench Press", unit = "kg"),
            MetricDefinition(id = 2L, name = "Sleep", unit = "hrs")
        )
        val logs = listOf(
            // Two metrics on the same date (d1)
            MetricLog(id = 1L, metricId = 1L, date = d1, value = 85.0),
            MetricLog(id = 2L, metricId = 2L, date = d1, value = 7.5),
            // Metric-only day (d3) with no DayEntry
            MetricLog(id = 3L, metricId = 1L, date = d3, value = 87.5)
        )

        val csv = CsvExporter.exportAllData(entries, metrics, logs)
        val parsed = CsvImporter.parse(csv).getOrThrow()

        assertEquals(0, parsed.skippedRows)
        assertEquals(2, parsed.dayRecords.size)
        val rec1 = parsed.dayRecords.first { it.date == d1 }
        assertEquals(9, rec1.rating)
        assertEquals("Hit \"PR\", felt great!\nNext line note", rec1.note)

        val rec2 = parsed.dayRecords.first { it.date == d2 }
        assertNull(rec2.rating)
        assertEquals("Note-only day with no rating", rec2.note)

        assertEquals(3, parsed.metricRecords.size)
        assertEquals(85.0, parsed.metricRecords.first { it.metricName == "Bench Press" && it.date == d1 }.value, 0.001)
        assertEquals(7.5, parsed.metricRecords.first { it.metricName == "Sleep" && it.date == d1 }.value, 0.001)
        assertEquals(87.5, parsed.metricRecords.first { it.metricName == "Bench Press" && it.date == d3 }.value, 0.001)
    }

    @Test
    fun `parses single graph CSV for custom metrics including quotes in graph title`() {
        val bench = MetricDefinition(id = 1L, name = "Bench, \"Flat\"", unit = "kg")
        val logs = listOf(
            MetricLog(1L, 1L, LocalDate(2026, 12, 2), 80.0),
            MetricLog(2L, 1L, LocalDate(2026, 12, 4), 82.5)
        )
        val series = GraphAnalyticsEngine.buildMetricSeries(bench, GraphTimeframe.WEEKLY, LocalDate(2026, 12, 5), logs)
        val csv = CsvExporter.exportGraphSeries(series)

        val parsed = CsvImporter.parse(csv).getOrThrow()
        assertTrue(parsed.dayRecords.isEmpty())
        assertEquals(2, parsed.metricRecords.size)
        assertEquals("Bench, \"Flat\"", parsed.metricRecords.first().metricName)
        assertEquals("kg", parsed.metricRecords.first().unit)
    }

    @Test
    fun `parses single graph Day Rating CSV into day ratings`() {
        val entries = listOf(
            DayEntry(LocalDate(2026, 12, 2), rating = 6),
            DayEntry(LocalDate(2026, 12, 4), rating = 9)
        )
        val series = GraphAnalyticsEngine.buildDayRatingSeries(GraphTimeframe.WEEKLY, LocalDate(2026, 12, 5), entries)
        val csv = CsvExporter.exportGraphSeries(series)

        val parsed = CsvImporter.parse(csv).getOrThrow()
        assertTrue(parsed.metricRecords.isEmpty())
        assertEquals(2, parsed.dayRecords.size)
        assertEquals(6, parsed.dayRecords[0].rating)
        assertEquals(9, parsed.dayRecords[1].rating)
    }

    @Test
    fun `handles UTF-8 BOM and Windows CRLF line endings`() {
        val csv = "\uFEFFdate,day_rating,day_note,metric_name,metric_value,metric_unit\r\n" +
            "2026-12-03,8,\"Solid, steady\",Bench Press,82.5,kg\r\n"

        val parsed = CsvImporter.parse(csv).getOrThrow()
        assertEquals(1, parsed.dayRecords.size)
        assertEquals(8, parsed.dayRecords.first().rating)
        assertEquals("Solid, steady", parsed.dayRecords.first().note)
        assertEquals(1, parsed.metricRecords.size)
        assertEquals(82.5, parsed.metricRecords.first().value, 0.001)
    }

    @Test
    fun `matches metric names case-insensitively and preserves untouched existing data on overwrite`() = runTest {
        val untouchedDate = LocalDate(2026, 11, 15)
        val conflictDate = LocalDate(2026, 12, 2)
        val fillDate = LocalDate(2026, 12, 4)
        val newDate = LocalDate(2026, 12, 5)

        val existingEntries = listOf(
            DayEntry(untouchedDate, rating = 6, note = "Untouched historical day"),
            DayEntry(conflictDate, rating = 7, note = "Existing note"),
            DayEntry(fillDate, rating = 8, note = "")
        )
        val existingMetrics = listOf(MetricDefinition(id = 1L, name = "Bench Press", unit = "kg"))
        val existingLogs = listOf(
            MetricLog(id = 1L, metricId = 1L, date = untouchedDate, value = 72.5),
            MetricLog(id = 2L, metricId = 1L, date = conflictDate, value = 80.0)
        )

        // Notice lowercase "bench press" should match existing "Bench Press" without duplicating!
        val csv = """
            date,day_rating,day_note,metric_name,metric_value,metric_unit
            2026-12-02,5,New note,bench press,85.0,kg
            2026-12-04,8,Added note,,,
            2026-12-05,10,Brand new day,Sleep,8.0,hrs
        """.trimIndent()

        val parsed = CsvImporter.parse(csv).getOrThrow()
        val preview = CsvImporter.analyzeConflicts(parsed, existingEntries, existingMetrics, existingLogs)

        assertTrue(preview.hasConflicts)
        assertEquals(1, preview.ratingConflictsCount)
        assertEquals(1, preview.noteConflictsCount)
        assertEquals(1, preview.metricLogConflictsCount)
        assertEquals(3, preview.totalConflictsCount)
        assertEquals(listOf("Sleep"), preview.newMetricNames)
        assertEquals(listOf(conflictDate), preview.sampleConflictDates)

        // Strategy A: PRIORITIZE_CURRENT keeps existing conflictDate values, fills blank fillDate note, adds newDate + Sleep
        val repoCurrent = InMemoryCalendarRepository(existingEntries, existingMetrics, existingLogs)
        val currentSummary = repoCurrent.applyCsvImport(parsed, ImportConflictStrategy.PRIORITIZE_CURRENT)
        val currentEntries = repoCurrent.observeAllDayEntries().first().associateBy { it.date }
        val currentLogs = repoCurrent.observeAllMetricLogs().first()

        assertEquals(7, currentEntries[conflictDate]?.rating)
        assertEquals("Existing note", currentEntries[conflictDate]?.note)
        assertEquals("Added note", currentEntries[fillDate]?.note)
        assertEquals(10, currentEntries[newDate]?.rating)
        assertEquals("Untouched historical day", currentEntries[untouchedDate]?.note)
        assertEquals(80.0, currentLogs.first { it.metricId == 1L && it.date == conflictDate }.value, 0.001)
        assertEquals(2, repoCurrent.observeMetrics().first().size) // Bench Press + Sleep (no duplicate!)
        assertEquals(1, currentSummary.createdMetricsCount)

        // Strategy B: PRIORITIZE_IMPORTED overwrites conflictDate while preserving untouchedDate!
        val repoImported = InMemoryCalendarRepository(existingEntries, existingMetrics, existingLogs)
        repoImported.applyCsvImport(parsed, ImportConflictStrategy.PRIORITIZE_IMPORTED)
        val importedEntries = repoImported.observeAllDayEntries().first().associateBy { it.date }
        val importedLogs = repoImported.observeAllMetricLogs().first()

        assertEquals(5, importedEntries[conflictDate]?.rating)
        assertEquals("New note", importedEntries[conflictDate]?.note)
        assertEquals("Added note", importedEntries[fillDate]?.note)
        assertEquals("Untouched historical day", importedEntries[untouchedDate]?.note)
        assertEquals(72.5, importedLogs.first { it.metricId == 1L && it.date == untouchedDate }.value, 0.001)
        assertEquals(85.0, importedLogs.first { it.metricId == 1L && it.date == conflictDate }.value, 0.001)
        assertEquals(2, repoImported.observeMetrics().first().size)
    }

    @Test
    fun `identical values and whitespace-only note differences report zero conflicts`() {
        val d1 = LocalDate(2026, 12, 2)
        val existingEntries = listOf(DayEntry(d1, rating = 8, note = "Same note"))
        val existingMetrics = listOf(MetricDefinition(id = 1L, name = "Bench Press", unit = "kg"))
        val existingLogs = listOf(MetricLog(id = 1L, metricId = 1L, date = d1, value = 80.0))

        val csv = """
            date,day_rating,day_note,metric_name,metric_value,metric_unit
            2026-12-02,8,  Same note  ,Bench Press,80.0,kg
        """.trimIndent()

        val parsed = CsvImporter.parse(csv).getOrThrow()
        val preview = CsvImporter.analyzeConflicts(parsed, existingEntries, existingMetrics, existingLogs)
        assertFalse(preview.hasConflicts)
    }

    @Test
    fun `rejects empty, header-only, and unknown CSVs and counts malformed rows cleanly`() {
        assertTrue(CsvImporter.parse("").isFailure)
        assertTrue(CsvImporter.parse("date,day_rating,day_note\n").isFailure)
        assertTrue(CsvImporter.parse("foo,bar,baz\n1,2,3\n").isFailure)

        val mixedCsv = """
            date,day_rating,day_note,metric_name,metric_value,metric_unit
            not-a-date,8,Bad date row,,,
            2026-12-01,99,,Bench Press,NaN,kg
            2026-12-02,7,Valid row,Bench Press,80.0,kg
        """.trimIndent()

        val parsed = CsvImporter.parse(mixedCsv).getOrThrow()
        assertEquals(2, parsed.skippedRows)
        assertEquals(1, parsed.dayRecords.size)
        assertEquals(1, parsed.metricRecords.size)
    }

    @Test
    fun `MainViewModel prepares and executes CSV import end to end`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val d1 = LocalDate(2026, 12, 2)
            val repo = InMemoryCalendarRepository(
                initialEntries = listOf(DayEntry(d1, rating = 6, note = "Old"))
            )
            val vm = MainViewModel(repo, todayProvider = { LocalDate(2026, 12, 5) })
            // Trigger uiState collection so combine populates from repository
            val initialState = vm.uiState.first { it.entriesByDate.containsKey(d1) }
            assertEquals(6, initialState.entriesByDate[d1]?.rating)

            val csv = """
                date,day_rating,day_note,metric_name,metric_value,metric_unit
                2026-12-02,9,Updated,Bench Press,82.5,kg
            """.trimIndent()

            val preview = vm.prepareCsvImport(csv).getOrThrow()
            assertTrue(preview.hasConflicts)
            assertEquals(1, preview.ratingConflictsCount)
            assertEquals(1, preview.noteConflictsCount)

            var summary: ImportResultSummary? = null
            vm.executeCsvImport(preview, ImportConflictStrategy.PRIORITIZE_CURRENT) { summary = it }
            advanceUntilIdle()

            assertEquals(0, summary?.appliedDayUpdates)
            assertEquals(1, summary?.appliedMetricLogs)
            assertEquals(1, summary?.createdMetricsCount)
            assertEquals(6, repo.observeAllDayEntries().first().first { it.date == d1 }.rating)
            assertEquals(82.5, repo.observeAllMetricLogs().first().first().value, 0.001)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
