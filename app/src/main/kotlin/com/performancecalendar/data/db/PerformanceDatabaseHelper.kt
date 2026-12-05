package com.performancecalendar.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Android SQLiteOpenHelper managing the PerformanceCalendar local database.
 * Enforces SQLite foreign key constraints so deleting a MetricDefinition cleanly
 * cascades to its MetricLogs and SavedGraphs.
 */
class PerformanceDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DatabaseSchema.DATABASE_NAME,
    null,
    DatabaseSchema.DATABASE_VERSION
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(DatabaseSchema.DayEntries.CREATE_SQL)
        db.execSQL(DatabaseSchema.MetricDefinitions.CREATE_SQL)
        db.execSQL(DatabaseSchema.MetricLogs.CREATE_SQL)
        db.execSQL(DatabaseSchema.MetricLogs.CREATE_IDX_METRIC_DATE)
        db.execSQL(DatabaseSchema.MetricLogs.CREATE_IDX_DATE)
        db.execSQL(DatabaseSchema.SavedGraphs.CREATE_SQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 initial schema; future schema migrations will run stepwise here.
    }
}
