package com.performancecalendar.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingColorEngineTest {

    @Test
    fun `anchor ratings map to exact red-orange-yellow-green stops`() {
        assertEquals(RgbColor(0xE5, 0x39, 0x35), RatingColorEngine.colorForRating(1))
        assertEquals(RgbColor(0xFB, 0x8C, 0x00), RatingColorEngine.colorForRating(4))
        assertEquals(RgbColor(0xFD, 0xD8, 0x35), RatingColorEngine.colorForRating(7))
        assertEquals(RgbColor(0x43, 0xA0, 0x47), RatingColorEngine.colorForRating(10))
    }

    @Test
    fun `fractional average ratings interpolate smoothly between stops`() {
        val midOrangeYellow = RatingColorEngine.colorForRating(5.5)
        assertTrue(midOrangeYellow.r in 0xFB..0xFD)
        assertTrue(midOrangeYellow.g in 0x8C..0xD8)
        assertTrue(midOrangeYellow.b in 0x00..0x35)
    }

    @Test
    fun `out of bounds ratings clamp safely`() {
        assertEquals(RatingColorEngine.colorForRating(1), RatingColorEngine.colorForRating(-5.0))
        assertEquals(RatingColorEngine.colorForRating(10), RatingColorEngine.colorForRating(99.0))
    }

    @Test
    fun `averageRating ignores empty lists and calculates exact mean`() {
        assertNull(RatingColorEngine.averageRating(emptyList()))
        assertEquals(7.5, RatingColorEngine.averageRating(listOf(5, 10))!!, 0.0001)
    }

    @Test
    fun `bright yellow prefers dark text while deep red prefers light text`() {
        assertTrue(RatingColorEngine.colorForRating(7).preferDarkText())
        assertFalse(RatingColorEngine.colorForRating(1).preferDarkText())
    }
}
