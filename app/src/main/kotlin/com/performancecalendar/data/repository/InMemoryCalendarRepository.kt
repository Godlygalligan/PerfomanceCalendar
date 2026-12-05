package com.performancecalendar.data.repository

import com.performancecalendar.domain.engine.ImportConflictStrategy
import com.performancecalendar.domain.engine.ImportResultSummary
import com.performancecalendar.domain.engine.ParsedCsvImport
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.SavedGraph
import com.performancecalendar.domain.repository.CalendarRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/**
 * Pure Kotlin in-memory [CalendarRepository] used for Compose `@Preview`s and fast JVM unit tests.
 */
class InMemoryCalendarRepository(
    initialEntries: List<DayEntry> = emptyList(),
    initialMetrics: List<MetricDefinition> = emptyList(),
    initialLogs: List<MetricLog> = emptyList(),
    initialSavedGraphs: List<SavedGraph> = emptyList()
) : CalendarRepository {

    private var nextMetricId = (initialMetrics.maxOfOrNull { it.id } ?: 0L) + 1L
    private var nextLogId = (initialLogs.maxOfOrNull { it.id } ?: 0L) + 1L
    private var nextGraphId = (initialSavedGraphs.maxOfOrNull { it.id } ?: 0L) + 1L

    private val entriesFlow = MutableStateFlow(initialEntries.sortedBy { it.date })
    private val metricsFlow = MutableStateFlow(initialMetrics)
    private val logsFlow = MutableStateFlow(initialLogs.sortedBy { it.date })
    private val graphsFlow = MutableStateFlow(initialSavedGraphs)

    override fun observeAllDayEntries(): Flow<List<DayEntry>> = entriesFlow
    override fun observeMetrics(includeArchived: Boolean): Flow<List<MetricDefinition>> =
        metricsFlow.map { list -> if (includeArchived) list else list.filterNot { it.archived } }
    override fun observeAllMetricLogs(): Flow<List<MetricLog>> = logsFlow
    override fun observeSavedGraphs(): Flow<List<SavedGraph>> = graphsFlow

    override suspend fun upsertDayEntry(entry: DayEntry) {
        val current = entriesFlow.value.filterNot { it.date == entry.date }
        entriesFlow.value = if (entry.hasContent) (current + entry).sortedBy { it.date } else current
    }

    override suspend fun deleteDayEntry(date: LocalDate) {
        entriesFlow.value = entriesFlow.value.filterNot { it.date == date }
    }

    override suspend fun upsertMetric(metric: MetricDefinition): Long {
        val assigned = if (metric.id == 0L) metric.copy(id = nextMetricId++) else metric
        metricsFlow.value = (metricsFlow.value.filterNot { it.id == assigned.id } + assigned)
            .sortedBy { it.name.lowercase() }
        return assigned.id
    }

    override suspend fun deleteMetric(metricId: Long) {
        metricsFlow.value = metricsFlow.value.filterNot { it.id == metricId }
        logsFlow.value = logsFlow.value.filterNot { it.metricId == metricId }
        graphsFlow.value = graphsFlow.value.filterNot { it.metricId == metricId }
    }

    override suspend fun upsertMetricLog(log: MetricLog) {
        val existing = logsFlow.value.find { it.metricId == log.metricId && it.date == log.date }
        val assigned = log.copy(id = existing?.id ?: nextLogId++)
        logsFlow.value = (logsFlow.value.filterNot { it.metricId == log.metricId && it.date == log.date } + assigned)
            .sortedBy { it.date }
    }

    override suspend fun deleteMetricLog(metricId: Long, date: LocalDate) {
        logsFlow.value = logsFlow.value.filterNot { it.metricId == metricId && it.date == date }
    }

    override suspend fun saveGraph(graph: SavedGraph): Long {
        val assigned = if (graph.id == 0L) graph.copy(id = nextGraphId++) else graph
        graphsFlow.value = (graphsFlow.value.filterNot { it.id == assigned.id } + assigned)
            .sortedByDescending { it.createdAtEpochMillis }
        return assigned.id
    }

    override suspend fun renameSavedGraph(graphId: Long, newName: String) {
        graphsFlow.value = graphsFlow.value.map { if (it.id == graphId) it.copy(name = newName.trim()) else it }
    }

    override suspend fun deleteSavedGraph(graphId: Long) {
        graphsFlow.value = graphsFlow.value.filterNot { it.id == graphId }
    }

    override suspend fun applyCsvImport(
        parsed: ParsedCsvImport,
        strategy: ImportConflictStrategy
    ): ImportResultSummary {
        var appliedDayUpdates = 0
        var appliedMetricLogs = 0
        var createdMetricsCount = 0

        val entriesByDate = entriesFlow.value.associateBy { it.date }.toMutableMap()
        for (incoming in parsed.dayRecords) {
            val existing = entriesByDate[incoming.date]
            val finalRating = when {
                incoming.rating == null -> existing?.rating
                existing?.rating == null -> incoming.rating
                strategy == ImportConflictStrategy.PRIORITIZE_IMPORTED -> incoming.rating
                else -> existing.rating
            }
            val finalNote = when {
                incoming.note.isBlank() -> existing?.note ?: ""
                existing == null || existing.note.isBlank() -> incoming.note
                existing.note.trim() == incoming.note.trim() -> existing.note
                strategy == ImportConflictStrategy.PRIORITIZE_IMPORTED -> incoming.note
                else -> existing.note
            }
            val changed = existing == null || existing.rating != finalRating || existing.note != finalNote
            if (changed && (finalRating != null || finalNote.isNotBlank())) {
                entriesByDate[incoming.date] = DayEntry(incoming.date, finalRating, finalNote)
                appliedDayUpdates++
            }
        }
        entriesFlow.value = entriesByDate.values.sortedBy { it.date }

        val metricIdByLowerName = metricsFlow.value.associate { it.name.trim().lowercase() to it.id }.toMutableMap()
        val logsByKey = logsFlow.value.associateBy { it.metricId to it.date }.toMutableMap()
        for (incoming in parsed.metricRecords) {
            val key = incoming.metricName.trim().lowercase()
            val metricId = metricIdByLowerName[key] ?: run {
                val createdId = upsertMetric(
                    MetricDefinition(name = incoming.metricName.trim(), unit = incoming.unit.trim())
                )
                metricIdByLowerName[key] = createdId
                createdMetricsCount++
                createdId
            }
            val existingLog = logsByKey[metricId to incoming.date]
            val shouldWrite = when {
                existingLog == null -> true
                kotlin.math.abs(existingLog.value - incoming.value) <= 1e-6 -> false
                strategy == ImportConflictStrategy.PRIORITIZE_IMPORTED -> true
                else -> false
            }
            if (shouldWrite) {
                val log = MetricLog(id = existingLog?.id ?: nextLogId++, metricId = metricId, date = incoming.date, value = incoming.value)
                logsByKey[metricId to incoming.date] = log
                appliedMetricLogs++
            }
        }
        logsFlow.value = logsByKey.values.sortedBy { it.date }

        return ImportResultSummary(
            appliedDayUpdates = appliedDayUpdates,
            appliedMetricLogs = appliedMetricLogs,
            createdMetricsCount = createdMetricsCount,
            skippedRows = parsed.skippedRows
        )
    }

    override suspend fun seedSampleData(today: LocalDate) = Unit

    override suspend fun clearAllData() {
        entriesFlow.value = emptyList()
        metricsFlow.value = emptyList()
        logsFlow.value = emptyList()
        graphsFlow.value = emptyList()
    }
}
