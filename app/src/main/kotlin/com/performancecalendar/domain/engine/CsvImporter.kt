package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import kotlinx.datetime.LocalDate

enum class ImportConflictStrategy {
    /** Keep existing app data when a date/field already has a value; only fill in missing data. */
    PRIORITIZE_CURRENT,
    /** Overwrite conflicting existing ratings, notes, and metric values with the imported CSV data. */
    PRIORITIZE_IMPORTED
}

data class ImportedDayRecord(
    val date: LocalDate,
    val rating: Int?,
    val note: String
)

data class ImportedMetricRecord(
    val metricName: String,
    val unit: String,
    val date: LocalDate,
    val value: Double
)

data class ParsedCsvImport(
    val dayRecords: List<ImportedDayRecord>,
    val metricRecords: List<ImportedMetricRecord>,
    val skippedRows: Int
) {
    val isEmpty: Boolean
        get() = dayRecords.isEmpty() && metricRecords.isEmpty()
}

data class ImportPreview(
    val parsed: ParsedCsvImport,
    val newDayEntriesCount: Int,
    val newMetricLogsCount: Int,
    val newMetricNames: List<String>,
    val ratingConflictsCount: Int,
    val noteConflictsCount: Int,
    val metricLogConflictsCount: Int,
    val sampleConflictDates: List<LocalDate>
) {
    val totalConflictsCount: Int
        get() = ratingConflictsCount + noteConflictsCount + metricLogConflictsCount

    val hasConflicts: Boolean
        get() = totalConflictsCount > 0
}

data class ImportResultSummary(
    val appliedDayUpdates: Int,
    val appliedMetricLogs: Int,
    val createdMetricsCount: Int,
    val skippedRows: Int
)

/**
 * Pure Kotlin RFC-4180 CSV importer & conflict analyzer supporting both:
 * 1. Full Backup CSV (`date,day_rating,day_note,metric_name,metric_value,metric_unit`)
 * 2. Single-Graph CSV (`# Graph: <Name>` + `date,value,unit`)
 */
object CsvImporter {

    fun parse(csvText: String): Result<ParsedCsvImport> {
        val cleaned = csvText.removePrefix("\uFEFF")
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("The selected CSV file is empty."))
        }

        // Extract leading `#` metadata comment lines BEFORE RFC-4180 tokenization
        // so quotes inside `# Graph: ...` titles can never disrupt CSV quote parsing.
        var metadataGraphTitle: String? = null
        val remainingLines = mutableListOf<String>()
        var readingHeaderComments = true
        for (line in cleaned.split("\r\n", "\n", "\r")) {
            val trimmed = line.trim()
            if (readingHeaderComments && trimmed.isEmpty()) continue
            if (readingHeaderComments && trimmed.startsWith("#")) {
                if (trimmed.startsWith("# Graph:", ignoreCase = true)) {
                    metadataGraphTitle = trimmed.substringAfter(":").trim()
                }
                continue
            }
            readingHeaderComments = false
            remainingLines.add(line)
        }

        val dataRows = parseCsvRows(remainingLines.joinToString("\n"))
            .filterNot { row -> row.size == 1 && row[0].isBlank() }

        if (dataRows.size < 2) {
            return Result.failure(IllegalArgumentException("No data rows found in the CSV file."))
        }

        val header = dataRows.first().map { it.trim().lowercase() }
        val rows = dataRows.drop(1)

        return when {
            header.contains("date") && (header.contains("day_rating") || header.contains("metric_name")) ->
                parseFullBackup(header, rows)
            header.contains("date") && header.contains("value") ->
                parseSingleSeries(header, rows, metadataGraphTitle)
            else ->
                Result.failure(
                    IllegalArgumentException(
                        "Unrecognized CSV header. Expected Performance Calendar backup or graph CSV columns."
                    )
                )
        }
    }

    private fun parseFullBackup(header: List<String>, rows: List<List<String>>): Result<ParsedCsvImport> {
        val dateIdx = header.indexOf("date")
        val ratingIdx = header.indexOf("day_rating")
        val noteIdx = header.indexOf("day_note")
        val metricNameIdx = header.indexOf("metric_name")
        val metricValIdx = header.indexOf("metric_value")
        val metricUnitIdx = header.indexOf("metric_unit")

        val daysByDate = linkedMapOf<LocalDate, ImportedDayRecord>()
        val metricsByKey = linkedMapOf<Pair<String, LocalDate>, ImportedMetricRecord>()
        var skipped = 0

        for (row in rows) {
            if (row.all { it.isBlank() }) continue
            val rawDate = row.getOrNull(dateIdx)?.trim().orEmpty()
            val date = runCatching { LocalDate.parse(rawDate) }.getOrNull()
            if (date == null) {
                skipped++
                continue
            }

            val rawRating = if (ratingIdx >= 0) row.getOrNull(ratingIdx)?.trim().orEmpty() else ""
            val rating = rawRating.toIntOrNull()?.takeIf { it in 1..10 }
            val invalidRating = rawRating.isNotBlank() && rating == null
            val note = if (noteIdx >= 0) row.getOrNull(noteIdx)?.trim().orEmpty() else ""

            if (rating != null || note.isNotBlank()) {
                val prev = daysByDate[date]
                daysByDate[date] = ImportedDayRecord(
                    date = date,
                    rating = rating ?: prev?.rating,
                    note = if (note.isNotBlank()) note else (prev?.note ?: "")
                )
            }

            val metricName = if (metricNameIdx >= 0) row.getOrNull(metricNameIdx)?.trim().orEmpty() else ""
            val rawVal = if (metricValIdx >= 0) row.getOrNull(metricValIdx)?.trim().orEmpty() else ""
            val metricVal = rawVal.toDoubleOrNull()?.takeIf { it.isFinite() }
            val invalidMetric = (metricName.isNotBlank() && metricVal == null) ||
                (rawVal.isNotBlank() && (metricVal == null || metricName.isBlank()))
            val metricUnit = if (metricUnitIdx >= 0) row.getOrNull(metricUnitIdx)?.trim().orEmpty() else ""

            if (metricName.isNotBlank() && metricVal != null) {
                metricsByKey[metricName.lowercase() to date] = ImportedMetricRecord(
                    metricName = metricName,
                    unit = metricUnit,
                    date = date,
                    value = metricVal
                )
            }

            if (invalidRating || invalidMetric) {
                skipped++
            }
        }

        val parsed = ParsedCsvImport(
            dayRecords = daysByDate.values.toList(),
            metricRecords = metricsByKey.values.toList(),
            skippedRows = skipped
        )
        return if (parsed.isEmpty) {
            Result.failure(IllegalArgumentException("No valid entries could be read from the CSV file."))
        } else {
            Result.success(parsed)
        }
    }

    private fun parseSingleSeries(
        header: List<String>,
        rows: List<List<String>>,
        graphTitle: String?
    ): Result<ParsedCsvImport> {
        val dateIdx = header.indexOf("date")
        val valueIdx = header.indexOf("value")
        val unitIdx = header.indexOf("unit")

        val isDayRating = graphTitle.equals("Day Rating", ignoreCase = true)
        val dayRecords = linkedMapOf<LocalDate, ImportedDayRecord>()
        val metricRecords = linkedMapOf<Pair<String, LocalDate>, ImportedMetricRecord>()
        val fallbackMetricName = graphTitle?.takeIf { it.isNotBlank() } ?: "Imported Metric"
        var skipped = 0

        for (row in rows) {
            if (row.all { it.isBlank() }) continue
            val date = runCatching { LocalDate.parse(row.getOrNull(dateIdx)?.trim().orEmpty()) }.getOrNull()
            val value = row.getOrNull(valueIdx)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }
            val unit = if (unitIdx >= 0) row.getOrNull(unitIdx)?.trim().orEmpty() else ""

            if (date == null || value == null) {
                skipped++
                continue
            }

            if (isDayRating || unit == "/ 10") {
                val ratingInt = kotlin.math.round(value).toInt().coerceIn(1, 10)
                dayRecords[date] = ImportedDayRecord(date = date, rating = ratingInt, note = "")
            } else {
                metricRecords[fallbackMetricName.lowercase() to date] = ImportedMetricRecord(
                    metricName = fallbackMetricName,
                    unit = unit,
                    date = date,
                    value = value
                )
            }
        }

        val parsed = ParsedCsvImport(
            dayRecords = dayRecords.values.toList(),
            metricRecords = metricRecords.values.toList(),
            skippedRows = skipped
        )
        return if (parsed.isEmpty) {
            Result.failure(IllegalArgumentException("No valid entries could be read from the CSV file."))
        } else {
            Result.success(parsed)
        }
    }

    /**
     * Compares [parsed] against the user's current database state to identify any exact
     * conflicts where incoming values differ from existing recorded data.
     */
    fun analyzeConflicts(
        parsed: ParsedCsvImport,
        existingEntries: List<DayEntry>,
        existingMetrics: List<MetricDefinition>,
        existingLogs: List<MetricLog>
    ): ImportPreview {
        val entryByDate = existingEntries.associateBy { it.date }
        val metricByLowerName = existingMetrics.associateBy { it.name.trim().lowercase() }
        val logByMetricAndDate = existingLogs.associateBy { it.metricId to it.date }

        var newDayCount = 0
        var ratingConflicts = 0
        var noteConflicts = 0
        val conflictDates = linkedSetOf<LocalDate>()

        for (incoming in parsed.dayRecords) {
            val existing = entryByDate[incoming.date]
            if (existing == null || !existing.hasContent) {
                newDayCount++
                continue
            }
            var hadConflict = false
            var addsNewField = false

            if (incoming.rating != null) {
                if (existing.rating == null) {
                    addsNewField = true
                } else if (existing.rating != incoming.rating) {
                    ratingConflicts++
                    conflictDates.add(incoming.date)
                    hadConflict = true
                }
            }

            if (incoming.note.isNotBlank()) {
                if (existing.note.isBlank()) {
                    addsNewField = true
                } else if (existing.note.trim() != incoming.note.trim()) {
                    noteConflicts++
                    conflictDates.add(incoming.date)
                    hadConflict = true
                }
            }

            if (addsNewField && !hadConflict) {
                newDayCount++
            }
        }

        var newMetricLogsCount = 0
        var metricLogConflicts = 0
        val newMetricNames = linkedSetOf<String>()

        for (incoming in parsed.metricRecords) {
            val key = incoming.metricName.trim().lowercase()
            val existingMetric = metricByLowerName[key]
            if (existingMetric == null) {
                newMetricNames.add(incoming.metricName.trim())
                newMetricLogsCount++
            } else {
                val existingLog = logByMetricAndDate[existingMetric.id to incoming.date]
                if (existingLog == null) {
                    newMetricLogsCount++
                } else if (kotlin.math.abs(existingLog.value - incoming.value) > 1e-6) {
                    metricLogConflicts++
                    conflictDates.add(incoming.date)
                }
            }
        }

        return ImportPreview(
            parsed = parsed,
            newDayEntriesCount = newDayCount,
            newMetricLogsCount = newMetricLogsCount,
            newMetricNames = newMetricNames.toList(),
            ratingConflictsCount = ratingConflicts,
            noteConflictsCount = noteConflicts,
            metricLogConflictsCount = metricLogConflicts,
            sampleConflictDates = conflictDates.sorted().take(3)
        )
    }

    /**
     * Full RFC-4180 CSV tokenizer supporting quoted fields, embedded commas, escaped quotes (`""`),
     * and embedded newlines inside quoted daily notes.
     */
    internal fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && input[i + 1] == '"') {
                        currentField.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentField.toString())
                        currentField.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < n && input[i + 1] == '\n') i++
                        currentRow.add(currentField.toString())
                        currentField.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }
}
