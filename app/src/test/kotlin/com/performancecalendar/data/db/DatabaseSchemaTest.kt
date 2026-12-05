package com.performancecalendar.data.db

import kotlinx.datetime.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Test

class DatabaseSchemaTest {

    @Test
    fun `scheduled days bitmask encodes and decodes losslessly`() {
        val wedFri = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        val mask = DatabaseSchema.encodeScheduledDays(wedFri)
        assertEquals(wedFri, DatabaseSchema.decodeScheduledDays(mask))

        assertEquals(emptySet<DayOfWeek>(), DatabaseSchema.decodeScheduledDays(DatabaseSchema.encodeScheduledDays(emptySet())))

        val allDays = DayOfWeek.entries.toSet()
        assertEquals(allDays, DatabaseSchema.decodeScheduledDays(DatabaseSchema.encodeScheduledDays(allDays)))
    }
}
