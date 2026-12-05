package com.performancecalendar.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.performancecalendar.data.db.DatabaseSchema
import com.performancecalendar.data.db.DatabaseSchema.DayEntries
import com.performancecalendar.data.db.DatabaseSchema.MetricDefinitions
import com.performancecalendar.data.db.DatabaseSchema.MetricLogs
import com.performancecalendar.data.db.DatabaseSchema.SavedGraphs
import com.performancecalendar.data.db.PerformanceDatabaseHelper
import com.performancecalendar.domain.engine.ImportConflictStrategy
import com.performancecalendar.domain.engine.ImportResultSummary
import com.performancecalendar.domain.engine.ParsedCsvImport
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphSourceType
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.SavedGraph
import com.performancecalendar.domain.repository.CalendarRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Android SQLite-backed reactive implementation of [CalendarRepository].
 * Keeps in-memory [MutableStateFlow] snapshots synchronized with SQLite on every write
 * so Compose screens react immediately with zero UI-thread database I/O.
 */
class SqliteCalendarRepository(
    private val dbHelper: PerformanceDatabaseHelper
) : CalendarRepository {

    private val dayEntriesFlow = MutableStateFlow<List<DayEntry>>(emptyList())
    private val metricsFlow = MutableStateFlow<List<MetricDefinition>>(emptyList())
    private val metricLogsFlow = MutableStateFlow<List<MetricLog>>(emptyList())
    private val savedGraphsFlow = MutableStateFlow<List<SavedGraph>>(emptyList())

    init {
        refreshAllSync()
    }

    override fun observeAllDayEntries(): Flow<List<DayEntry>> = dayEntriesFlow

    override fun observeMetrics(includeArchived: Boolean): Flow<List<MetricDefinition>> =
        metricsFlow.map { list -> if (includeArchived) list else list.filterNot { it.archived } }

    override fun observeAllMetricLogs(): Flow<List<MetricLog>> = metricLogsFlow

    override fun observeSavedGraphs(): Flow<List<SavedGraph>> = savedGraphsFlow

    override suspend fun upsertDayEntry(entry: DayEntry) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        if (!entry.hasContent) {
            db.delete(DayEntries.TABLE, "${DayEntries.COL_DATE} = ?", arrayOf(entry.date.toString()))
        } else {
            val values = ContentValues().apply {
                put(DayEntries.COL_DATE, entry.date.toString())
                if (entry.rating != null) {
                    put(DayEntries.COL_RATING, entry.rating)
                } else {
                    putNull(DayEntries.COL_RATING)
                }
                put(DayEntries.COL_NOTE, entry.note)
                put(DayEntries.COL_UPDATED_AT, System.currentTimeMillis())
            }
            db.insertWithOnConflict(DayEntries.TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
        dayEntriesFlow.value = queryDayEntries(db)
    }

    override suspend fun deleteDayEntry(date: LocalDate) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.delete(DayEntries.TABLE, "${DayEntries.COL_DATE} = ?", arrayOf(date.toString()))
        dayEntriesFlow.value = queryDayEntries(db)
    }

    override suspend fun upsertMetric(metric: MetricDefinition): Long = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MetricDefinitions.COL_NAME, metric.name.trim())
            put(MetricDefinitions.COL_UNIT, metric.unit.trim())
            put(MetricDefinitions.COL_COLOR_HEX, metric.colorHex)
            put(MetricDefinitions.COL_SCHEDULED_DAYS_MASK, DatabaseSchema.encodeScheduledDays(metric.scheduledDays))
            put(MetricDefinitions.COL_ARCHIVED, if (metric.archived) 1 else 0)
        }
        val rowId = if (metric.id == 0L) {
            values.put(MetricDefinitions.COL_CREATED_AT, if (metric.createdAtEpochMillis > 0L) metric.createdAtEpochMillis else now)
            db.insert(MetricDefinitions.TABLE, null, values)
        } else {
            db.update(
                MetricDefinitions.TABLE,
                values,
                "${MetricDefinitions.COL_ID} = ?",
                arrayOf(metric.id.toString())
            )
            metric.id
        }
        metricsFlow.value = queryMetrics(db)
        rowId
    }

    override suspend fun deleteMetric(metricId: Long) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.delete(MetricDefinitions.TABLE, "${MetricDefinitions.COL_ID} = ?", arrayOf(metricId.toString()))
        refreshAllSync()
    }

    override suspend fun upsertMetricLog(log: MetricLog) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(MetricLogs.COL_METRIC_ID, log.metricId)
            put(MetricLogs.COL_DATE, log.date.toString())
            put(MetricLogs.COL_VALUE, log.value)
            put(MetricLogs.COL_NOTE, log.note)
            put(MetricLogs.COL_UPDATED_AT, System.currentTimeMillis())
        }
        db.insertWithOnConflict(MetricLogs.TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        metricLogsFlow.value = queryMetricLogs(db)
    }

    override suspend fun deleteMetricLog(metricId: Long, date: LocalDate) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.delete(
            MetricLogs.TABLE,
            "${MetricLogs.COL_METRIC_ID} = ? AND ${MetricLogs.COL_DATE} = ?",
            arrayOf(metricId.toString(), date.toString())
        )
        metricLogsFlow.value = queryMetricLogs(db)
    }

    override suspend fun saveGraph(graph: SavedGraph): Long = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(SavedGraphs.COL_NAME, graph.name.trim())
            put(SavedGraphs.COL_SOURCE_TYPE, graph.sourceType.name)
            if (graph.metricId != null) {
                put(SavedGraphs.COL_METRIC_ID, graph.metricId)
            } else {
                putNull(SavedGraphs.COL_METRIC_ID)
            }
            put(SavedGraphs.COL_TIMEFRAME, graph.timeframe.name)
            put(SavedGraphs.COL_CHART_STYLE, graph.chartStyle.name)
            put(SavedGraphs.COL_SHOW_MOVING_AVG, if (graph.showMovingAverage) 1 else 0)
            put(SavedGraphs.COL_IS_ROLLING, if (graph.isRolling) 1 else 0)
            put(SavedGraphs.COL_ANCHOR_DATE, graph.anchorDate.toString())
            put(SavedGraphs.COL_CREATED_AT, if (graph.createdAtEpochMillis > 0L) graph.createdAtEpochMillis else now)
        }
        val id = if (graph.id == 0L) {
            db.insert(SavedGraphs.TABLE, null, values)
        } else {
            db.update(
                SavedGraphs.TABLE,
                values,
                "${SavedGraphs.COL_ID} = ?",
                arrayOf(graph.id.toString())
            )
            graph.id
        }
        savedGraphsFlow.value = querySavedGraphs(db)
        id
    }

    override suspend fun renameSavedGraph(graphId: Long, newName: String) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(SavedGraphs.COL_NAME, newName.trim())
        }
        db.update(SavedGraphs.TABLE, values, "${SavedGraphs.COL_ID} = ?", arrayOf(graphId.toString()))
        savedGraphsFlow.value = querySavedGraphs(db)
    }

    override suspend fun deleteSavedGraph(graphId: Long) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.delete(SavedGraphs.TABLE, "${SavedGraphs.COL_ID} = ?", arrayOf(graphId.toString()))
        savedGraphsFlow.value = querySavedGraphs(db)
    }

    override suspend fun applyCsvImport(
        parsed: ParsedCsvImport,
        strategy: ImportConflictStrategy
    ): ImportResultSummary = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        var appliedDayUpdates = 0
        var appliedMetricLogs = 0
        var createdMetricsCount = 0

        db.beginTransaction()
        try {
            val existingEntriesByDate = queryDayEntries(db).associateBy { it.date }.toMutableMap()
            val existingMetrics = queryMetrics(db).toMutableList()
            val metricIdByLowerName = existingMetrics.associate { it.name.trim().lowercase() to it.id }.toMutableMap()
            val existingLogsByKey = queryMetricLogs(db).associateBy { it.metricId to it.date }.toMutableMap()

            // 1. Merge day ratings and notes field-by-field according to priority strategy
            for (incoming in parsed.dayRecords) {
                val existing = existingEntriesByDate[incoming.date]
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

                val changed = existing == null ||
                    existing.rating != finalRating ||
                    existing.note != finalNote

                if (changed && (finalRating != null || finalNote.isNotBlank())) {
                    val values = ContentValues().apply {
                        put(DayEntries.COL_DATE, incoming.date.toString())
                        if (finalRating != null) put(DayEntries.COL_RATING, finalRating) else putNull(DayEntries.COL_RATING)
                        put(DayEntries.COL_NOTE, finalNote)
                        put(DayEntries.COL_UPDATED_AT, now)
                    }
                    db.insertWithOnConflict(DayEntries.TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                    existingEntriesByDate[incoming.date] = DayEntry(incoming.date, finalRating, finalNote, now)
                    appliedDayUpdates++
                }
            }

            // 2. Ensure referenced custom metrics exist and merge metric logs
            var nextColorIndex = existingMetrics.size
            for (incoming in parsed.metricRecords) {
                val normalizedName = incoming.metricName.trim()
                val key = normalizedName.lowercase()
                val metricId = metricIdByLowerName[key] ?: run {
                    val color = MetricDefinition.DEFAULT_METRIC_COLORS[nextColorIndex % MetricDefinition.DEFAULT_METRIC_COLORS.size]
                    nextColorIndex++
                    val newId = insertMetricTx(
                        db,
                        MetricDefinition(
                            name = normalizedName,
                            unit = incoming.unit.trim(),
                            colorHex = color,
                            scheduledDays = emptySet(),
                            createdAtEpochMillis = now
                        )
                    )
                    metricIdByLowerName[key] = newId
                    createdMetricsCount++
                    newId
                }

                val logKey = metricId to incoming.date
                val existingLog = existingLogsByKey[logKey]
                val shouldWrite = when {
                    existingLog == null -> true
                    kotlin.math.abs(existingLog.value - incoming.value) <= 1e-6 -> false
                    strategy == ImportConflictStrategy.PRIORITIZE_IMPORTED -> true
                    else -> false
                }

                if (shouldWrite) {
                    insertLogTx(db, metricId, incoming.date, incoming.value, now)
                    existingLogsByKey[logKey] = MetricLog(
                        metricId = metricId,
                        date = incoming.date,
                        value = incoming.value,
                        updatedAtEpochMillis = now
                    )
                    appliedMetricLogs++
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        refreshAllSync()
        ImportResultSummary(
            appliedDayUpdates = appliedDayUpdates,
            appliedMetricLogs = appliedMetricLogs,
            createdMetricsCount = createdMetricsCount,
            skippedRows = parsed.skippedRows
        )
    }

    override suspend fun clearAllData() = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(SavedGraphs.TABLE, null, null)
            db.delete(MetricLogs.TABLE, null, null)
            db.delete(MetricDefinitions.TABLE, null, null)
            db.delete(DayEntries.TABLE, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshAllSync()
    }

    /**
     * Seeds realistic sample training & wellbeing data across 120 days so users can
     * immediately explore red-orange-yellow-green calendar averages and sparse metric charts
     * (like Bench Press logged on Wednesdays and Fridays across Monthly / 3M / 6M / Yearly views).
     */
    override suspend fun seedSampleData(today: LocalDate) = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val benchId = insertMetricTx(
                db,
                MetricDefinition(
                    name = "Bench Press",
                    unit = "kg",
                    colorHex = 0xFF60CDFF,
                    scheduledDays = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                    createdAtEpochMillis = now
                )
            )
            val runId = insertMetricTx(
                db,
                MetricDefinition(
                    name = "Running Distance",
                    unit = "km",
                    colorHex = 0xFF6CCB5F,
                    scheduledDays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY),
                    createdAtEpochMillis = now
                )
            )
            val sleepId = insertMetricTx(
                db,
                MetricDefinition(
                    name = "Sleep",
                    unit = "hrs",
                    colorHex = 0xFFB48CFF,
                    scheduledDays = DayOfWeek.entries.toSet(),
                    createdAtEpochMillis = now
                )
            )

            var benchWeight = 70.0
            var benchSessions = 0
            val sampleNotes = listOf(
                "Strong focus block in the morning, energy stayed high.",
                "Felt a bit sluggish after lunch, took a short walk.",
                "Solid gym session — bar speed felt crisp on working sets.",
                "Late night debugging, need earlier sleep tomorrow.",
                "Great recovery day and clean nutrition.",
                "Tough workday, rating reflects fatigue rather than results.",
                "Personal best energy and mood all afternoon!"
            )

            val startDate = today.minus(DatePeriod(days = 119))
            for (offset in 0..119) {
                val date = startDate.plus(DatePeriod(days = offset))
                // Realistic wave of day ratings 2..10
                val wave = ((kotlin.math.sin(offset / 6.5) + 1.0) * 3.2 + 2.5 + ((offset * 7) % 3) * 0.6)
                val rating = wave.toInt().coerceIn(2, 10)
                val note = if (offset % 4 == 0 || offset == 119) sampleNotes[offset % sampleNotes.size] else ""

                val dayVals = ContentValues().apply {
                    put(DayEntries.COL_DATE, date.toString())
                    put(DayEntries.COL_RATING, rating)
                    put(DayEntries.COL_NOTE, note)
                    put(DayEntries.COL_UPDATED_AT, now)
                }
                db.insertWithOnConflict(DayEntries.TABLE, null, dayVals, SQLiteDatabase.CONFLICT_REPLACE)

                // Bench Press only on Wednesday & Friday (sparse metric!)
                if (date.dayOfWeek == DayOfWeek.WEDNESDAY || date.dayOfWeek == DayOfWeek.FRIDAY) {
                    benchSessions++
                    if (benchSessions % 3 == 0) benchWeight += 2.5
                    val variation = if (date.dayOfWeek == DayOfWeek.FRIDAY) 2.5 else 0.0
                    insertLogTx(db, benchId, date, benchWeight + variation, now)
                }

                // Running on Tue / Thu / Sat
                if (date.dayOfWeek in setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)) {
                    val baseKm = if (date.dayOfWeek == DayOfWeek.SATURDAY) 8.5 else 5.0
                    val progress = (offset / 30.0) * 0.6
                    val roundedKm = kotlin.math.round((baseKm + progress) * 10.0) / 10.0
                    insertLogTx(db, runId, date, roundedKm, now)
                }

                // Sleep logged most days
                if (offset % 5 != 0) {
                    val hrs = kotlin.math.round((6.2 + (rating / 10.0) * 2.1) * 10.0) / 10.0
                    insertLogTx(db, sleepId, date, hrs, now)
                }
            }

            // Two ready-to-open saved graphs
            insertSavedGraphTx(
                db,
                SavedGraph(
                    name = "Bench Press – 3M Progress",
                    sourceType = GraphSourceType.CUSTOM_METRIC,
                    metricId = benchId,
                    timeframe = GraphTimeframe.THREE_MONTHS,
                    chartStyle = ChartStyle.LINE,
                    showMovingAverage = true,
                    isRolling = true,
                    anchorDate = today,
                    createdAtEpochMillis = now
                )
            )
            insertSavedGraphTx(
                db,
                SavedGraph(
                    name = "Monthly Day Rating",
                    sourceType = GraphSourceType.DAY_RATING,
                    metricId = null,
                    timeframe = GraphTimeframe.MONTHLY,
                    chartStyle = ChartStyle.LINE,
                    showMovingAverage = true,
                    isRolling = true,
                    anchorDate = today,
                    createdAtEpochMillis = now
                )
            )

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshAllSync()
    }

    private fun insertMetricTx(db: SQLiteDatabase, m: MetricDefinition): Long {
        val values = ContentValues().apply {
            put(MetricDefinitions.COL_NAME, m.name)
            put(MetricDefinitions.COL_UNIT, m.unit)
            put(MetricDefinitions.COL_COLOR_HEX, m.colorHex)
            put(MetricDefinitions.COL_SCHEDULED_DAYS_MASK, DatabaseSchema.encodeScheduledDays(m.scheduledDays))
            put(MetricDefinitions.COL_CREATED_AT, m.createdAtEpochMillis)
            put(MetricDefinitions.COL_ARCHIVED, 0)
        }
        return db.insert(MetricDefinitions.TABLE, null, values)
    }

    private fun insertLogTx(db: SQLiteDatabase, metricId: Long, date: LocalDate, value: Double, now: Long) {
        val values = ContentValues().apply {
            put(MetricLogs.COL_METRIC_ID, metricId)
            put(MetricLogs.COL_DATE, date.toString())
            put(MetricLogs.COL_VALUE, value)
            put(MetricLogs.COL_NOTE, "")
            put(MetricLogs.COL_UPDATED_AT, now)
        }
        db.insertWithOnConflict(MetricLogs.TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun insertSavedGraphTx(db: SQLiteDatabase, g: SavedGraph) {
        val values = ContentValues().apply {
            put(SavedGraphs.COL_NAME, g.name)
            put(SavedGraphs.COL_SOURCE_TYPE, g.sourceType.name)
            if (g.metricId != null) put(SavedGraphs.COL_METRIC_ID, g.metricId) else putNull(SavedGraphs.COL_METRIC_ID)
            put(SavedGraphs.COL_TIMEFRAME, g.timeframe.name)
            put(SavedGraphs.COL_CHART_STYLE, g.chartStyle.name)
            put(SavedGraphs.COL_SHOW_MOVING_AVG, if (g.showMovingAverage) 1 else 0)
            put(SavedGraphs.COL_IS_ROLLING, if (g.isRolling) 1 else 0)
            put(SavedGraphs.COL_ANCHOR_DATE, g.anchorDate.toString())
            put(SavedGraphs.COL_CREATED_AT, g.createdAtEpochMillis)
        }
        db.insert(SavedGraphs.TABLE, null, values)
    }

    private fun refreshAllSync() {
        val db = dbHelper.readableDatabase
        dayEntriesFlow.value = queryDayEntries(db)
        metricsFlow.value = queryMetrics(db)
        metricLogsFlow.value = queryMetricLogs(db)
        savedGraphsFlow.value = querySavedGraphs(db)
    }

    private fun queryDayEntries(db: SQLiteDatabase): List<DayEntry> {
        val results = mutableListOf<DayEntry>()
        db.query(
            DayEntries.TABLE,
            arrayOf(DayEntries.COL_DATE, DayEntries.COL_RATING, DayEntries.COL_NOTE, DayEntries.COL_UPDATED_AT),
            null, null, null, null,
            "${DayEntries.COL_DATE} ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val date = LocalDate.parse(cursor.getString(0))
                val rating = if (cursor.isNull(1)) null else cursor.getInt(1)
                val note = cursor.getString(2) ?: ""
                val updatedAt = cursor.getLong(3)
                results.add(DayEntry(date = date, rating = rating, note = note, updatedAtEpochMillis = updatedAt))
            }
        }
        return results
    }

    private fun queryMetrics(db: SQLiteDatabase): List<MetricDefinition> {
        val results = mutableListOf<MetricDefinition>()
        db.query(
            MetricDefinitions.TABLE,
            arrayOf(
                MetricDefinitions.COL_ID,
                MetricDefinitions.COL_NAME,
                MetricDefinitions.COL_UNIT,
                MetricDefinitions.COL_COLOR_HEX,
                MetricDefinitions.COL_SCHEDULED_DAYS_MASK,
                MetricDefinitions.COL_CREATED_AT,
                MetricDefinitions.COL_ARCHIVED
            ),
            null, null, null, null,
            "${MetricDefinitions.COL_NAME} COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(
                    MetricDefinition(
                        id = cursor.getLong(0),
                        name = cursor.getString(1),
                        unit = cursor.getString(2) ?: "",
                        colorHex = cursor.getLong(3),
                        scheduledDays = DatabaseSchema.decodeScheduledDays(cursor.getInt(4)),
                        createdAtEpochMillis = cursor.getLong(5),
                        archived = cursor.getInt(6) != 0
                    )
                )
            }
        }
        return results
    }

    private fun queryMetricLogs(db: SQLiteDatabase): List<MetricLog> {
        val results = mutableListOf<MetricLog>()
        db.query(
            MetricLogs.TABLE,
            arrayOf(
                MetricLogs.COL_ID,
                MetricLogs.COL_METRIC_ID,
                MetricLogs.COL_DATE,
                MetricLogs.COL_VALUE,
                MetricLogs.COL_NOTE,
                MetricLogs.COL_UPDATED_AT
            ),
            null, null, null, null,
            "${MetricLogs.COL_DATE} ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(
                    MetricLog(
                        id = cursor.getLong(0),
                        metricId = cursor.getLong(1),
                        date = LocalDate.parse(cursor.getString(2)),
                        value = cursor.getDouble(3),
                        note = cursor.getString(4) ?: "",
                        updatedAtEpochMillis = cursor.getLong(5)
                    )
                )
            }
        }
        return results
    }

    private fun querySavedGraphs(db: SQLiteDatabase): List<SavedGraph> {
        val results = mutableListOf<SavedGraph>()
        db.query(
            SavedGraphs.TABLE,
            arrayOf(
                SavedGraphs.COL_ID,
                SavedGraphs.COL_NAME,
                SavedGraphs.COL_SOURCE_TYPE,
                SavedGraphs.COL_METRIC_ID,
                SavedGraphs.COL_TIMEFRAME,
                SavedGraphs.COL_CHART_STYLE,
                SavedGraphs.COL_SHOW_MOVING_AVG,
                SavedGraphs.COL_IS_ROLLING,
                SavedGraphs.COL_ANCHOR_DATE,
                SavedGraphs.COL_CREATED_AT
            ),
            null, null, null, null,
            "${SavedGraphs.COL_CREATED_AT} DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(
                    SavedGraph(
                        id = cursor.getLong(0),
                        name = cursor.getString(1),
                        sourceType = GraphSourceType.valueOf(cursor.getString(2)),
                        metricId = if (cursor.isNull(3)) null else cursor.getLong(3),
                        timeframe = GraphTimeframe.valueOf(cursor.getString(4)),
                        chartStyle = ChartStyle.valueOf(cursor.getString(5)),
                        showMovingAverage = cursor.getInt(6) != 0,
                        isRolling = cursor.getInt(7) != 0,
                        anchorDate = LocalDate.parse(cursor.getString(8)),
                        createdAtEpochMillis = cursor.getLong(9)
                    )
                )
            }
        }
        return results
    }
}
