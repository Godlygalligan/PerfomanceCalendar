package com.performancecalendar.domain.repository

import com.performancecalendar.domain.engine.ImportConflictStrategy
import com.performancecalendar.domain.engine.ImportResultSummary
import com.performancecalendar.domain.engine.ParsedCsvImport
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.SavedGraph
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * Storage-agnostic repository contract.
 * Android uses `SqliteCalendarRepository` backed by local SQLite.
 * Future Desktop (SQLite JDBC / SQLDelight) and Web (IndexedDB / OPFS) targets
 * simply provide their own implementation of this interface.
 */
interface CalendarRepository {
    fun observeAllDayEntries(): Flow<List<DayEntry>>
    fun observeMetrics(includeArchived: Boolean = false): Flow<List<MetricDefinition>>
    fun observeAllMetricLogs(): Flow<List<MetricLog>>
    fun observeSavedGraphs(): Flow<List<SavedGraph>>

    suspend fun upsertDayEntry(entry: DayEntry)
    suspend fun deleteDayEntry(date: LocalDate)

    suspend fun upsertMetric(metric: MetricDefinition): Long
    suspend fun deleteMetric(metricId: Long)

    suspend fun upsertMetricLog(log: MetricLog)
    suspend fun deleteMetricLog(metricId: Long, date: LocalDate)

    suspend fun saveGraph(graph: SavedGraph): Long
    suspend fun renameSavedGraph(graphId: Long, newName: String)
    suspend fun deleteSavedGraph(graphId: Long)

    suspend fun applyCsvImport(
        parsed: ParsedCsvImport,
        strategy: ImportConflictStrategy
    ): ImportResultSummary

    suspend fun seedSampleData(today: LocalDate)
    suspend fun clearAllData()
}
