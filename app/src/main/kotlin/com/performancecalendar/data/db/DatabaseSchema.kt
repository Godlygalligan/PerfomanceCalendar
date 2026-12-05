package com.performancecalendar.data.db

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber

/**
 * Relational SQLite schema definitions.
 * Standard SQL DDL is kept isolated here so migrating to SQLDelight / SQLite JDBC
 * on Desktop or wa-sqlite on Web can reuse the exact same table structure.
 */
object DatabaseSchema {
    const val DATABASE_NAME = "performance_calendar.db"
    const val DATABASE_VERSION = 1

    object DayEntries {
        const val TABLE = "day_entries"
        const val COL_DATE = "date" // ISO-8601 yyyy-MM-dd
        const val COL_RATING = "rating" // 1..10 nullable
        const val COL_NOTE = "note"
        const val COL_UPDATED_AT = "updated_at"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_DATE TEXT PRIMARY KEY NOT NULL,
                $COL_RATING INTEGER CHECK ($COL_RATING IS NULL OR ($COL_RATING >= 1 AND $COL_RATING <= 10)),
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_UPDATED_AT INTEGER NOT NULL
            );
        """
    }

    object MetricDefinitions {
        const val TABLE = "metric_definitions"
        const val COL_ID = "id"
        const val COL_NAME = "name"
        const val COL_UNIT = "unit"
        const val COL_COLOR_HEX = "color_hex"
        const val COL_SCHEDULED_DAYS_MASK = "scheduled_days_mask"
        const val COL_CREATED_AT = "created_at"
        const val COL_ARCHIVED = "archived"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_NAME TEXT NOT NULL,
                $COL_UNIT TEXT NOT NULL DEFAULT '',
                $COL_COLOR_HEX INTEGER NOT NULL,
                $COL_SCHEDULED_DAYS_MASK INTEGER NOT NULL DEFAULT 0,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_ARCHIVED INTEGER NOT NULL DEFAULT 0
            );
        """
    }

    object MetricLogs {
        const val TABLE = "metric_logs"
        const val COL_ID = "id"
        const val COL_METRIC_ID = "metric_id"
        const val COL_DATE = "date"
        const val COL_VALUE = "value"
        const val COL_NOTE = "note"
        const val COL_UPDATED_AT = "updated_at"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_METRIC_ID INTEGER NOT NULL,
                $COL_DATE TEXT NOT NULL,
                $COL_VALUE REAL NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_UPDATED_AT INTEGER NOT NULL,
                UNIQUE($COL_METRIC_ID, $COL_DATE),
                FOREIGN KEY($COL_METRIC_ID) REFERENCES ${MetricDefinitions.TABLE}(${MetricDefinitions.COL_ID}) ON DELETE CASCADE
            );
        """

        const val CREATE_IDX_METRIC_DATE = """
            CREATE INDEX IF NOT EXISTS idx_metric_logs_metric_date
            ON $TABLE ($COL_METRIC_ID, $COL_DATE);
        """

        const val CREATE_IDX_DATE = """
            CREATE INDEX IF NOT EXISTS idx_metric_logs_date
            ON $TABLE ($COL_DATE);
        """
    }

    object SavedGraphs {
        const val TABLE = "saved_graphs"
        const val COL_ID = "id"
        const val COL_NAME = "name"
        const val COL_SOURCE_TYPE = "source_type"
        const val COL_METRIC_ID = "metric_id"
        const val COL_TIMEFRAME = "timeframe"
        const val COL_CHART_STYLE = "chart_style"
        const val COL_SHOW_MOVING_AVG = "show_moving_average"
        const val COL_IS_ROLLING = "is_rolling"
        const val COL_ANCHOR_DATE = "anchor_date"
        const val COL_CREATED_AT = "created_at"

        const val CREATE_SQL = """
            CREATE TABLE IF NOT EXISTS $TABLE (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_NAME TEXT NOT NULL,
                $COL_SOURCE_TYPE TEXT NOT NULL,
                $COL_METRIC_ID INTEGER,
                $COL_TIMEFRAME TEXT NOT NULL,
                $COL_CHART_STYLE TEXT NOT NULL,
                $COL_SHOW_MOVING_AVG INTEGER NOT NULL DEFAULT 0,
                $COL_IS_ROLLING INTEGER NOT NULL DEFAULT 1,
                $COL_ANCHOR_DATE TEXT NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                FOREIGN KEY($COL_METRIC_ID) REFERENCES ${MetricDefinitions.TABLE}(${MetricDefinitions.COL_ID}) ON DELETE CASCADE
            );
        """
    }

    /** Encodes a Set<DayOfWeek> into a 7-bit integer mask (Mon = bit 0 .. Sun = bit 6). */
    fun encodeScheduledDays(days: Set<DayOfWeek>): Int {
        var mask = 0
        for (day in days) {
            mask = mask or (1 shl (day.isoDayNumber - 1))
        }
        return mask
    }

    /** Decodes a 7-bit integer mask back into Set<DayOfWeek>. */
    fun decodeScheduledDays(mask: Int): Set<DayOfWeek> {
        val result = mutableSetOf<DayOfWeek>()
        for (day in DayOfWeek.entries) {
            if ((mask and (1 shl (day.isoDayNumber - 1))) != 0) {
                result.add(day)
            }
        }
        return result
    }
}
