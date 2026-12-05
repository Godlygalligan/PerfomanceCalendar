package com.performancecalendar.domain.engine

import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog

/**
 * Pure Kotlin RFC-4180 CSV exporter for sharing individual graphs or full calendar backups.
 */
object CsvExporter {

    fun exportGraphSeries(series: GraphSeries): String {
        val sb = StringBuilder()
        sb.appendLine("# Graph: ${series.title}")
        sb.appendLine("# Timeframe: ${series.timeframe.displayName} (${series.window.label})")
        sb.appendLine("# Entries: ${series.stats.count}")
        sb.appendLine("date,value,unit")
        for (point in series.points) {
            sb.append(point.date.toString())
            sb.append(',')
            sb.append(point.value)
            sb.append(',')
            sb.appendLine(escapeCsv(series.unit))
        }
        return sb.toString()
    }

    fun exportAllData(
        entries: List<DayEntry>,
        metrics: List<MetricDefinition>,
        logs: List<MetricLog>
    ): String {
        val sb = StringBuilder()
        val metricById = metrics.associateBy { it.id }
        val entriesByDate = entries.associateBy { it.date }
        val logsByDate = logs.groupBy { it.date }
        val allDates = (entriesByDate.keys + logsByDate.keys).sorted()

        sb.appendLine("date,day_rating,day_note,metric_name,metric_value,metric_unit")
        for (date in allDates) {
            val entry = entriesByDate[date]
            val dayLogs = logsByDate[date].orEmpty()
            if (dayLogs.isEmpty()) {
                sb.append(date.toString()).append(',')
                sb.append(entry?.rating?.toString() ?: "").append(',')
                sb.append(escapeCsv(entry?.note ?: "")).append(',')
                sb.appendLine(",,")
            } else {
                for (log in dayLogs) {
                    val metric = metricById[log.metricId]
                    sb.append(date.toString()).append(',')
                    sb.append(entry?.rating?.toString() ?: "").append(',')
                    sb.append(escapeCsv(entry?.note ?: "")).append(',')
                    sb.append(escapeCsv(metric?.name ?: "Unknown")).append(',')
                    sb.append(log.value).append(',')
                    sb.appendLine(escapeCsv(metric?.unit ?: ""))
                }
            }
        }
        return sb.toString()
    }

    private fun escapeCsv(field: String): String {
        val needsQuotes = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) field else "\"${field.replace("\"", "\"\"")}\""
    }
}
