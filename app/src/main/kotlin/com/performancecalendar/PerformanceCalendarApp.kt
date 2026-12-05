package com.performancecalendar

import android.app.Application
import com.performancecalendar.data.db.PerformanceDatabaseHelper
import com.performancecalendar.data.repository.SqliteCalendarRepository
import com.performancecalendar.domain.repository.CalendarRepository

/**
 * Simple manual dependency container on Application so the project has zero
 * reflection/annotation-processor overhead and clean constructor injection.
 */
class PerformanceCalendarApp : Application() {

    lateinit var repository: CalendarRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val dbHelper = PerformanceDatabaseHelper(this)
        repository = SqliteCalendarRepository(dbHelper)
    }
}
