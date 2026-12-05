package com.performancecalendar.domain.engine

import kotlin.math.roundToInt

/**
 * Pure Kotlin color interpolation engine for the 1–10 day rating scale:
 *   1.0 -> Red    (#E53935)
 *   4.0 -> Orange (#FB8C00)
 *   7.0 -> Yellow (#FDD835)
 *  10.0 -> Green  (#43A047)
 *
 * Works smoothly for both integer daily ratings (1..10) and fractional
 * weekly / monthly average ratings (e.g., 6.35).
 */
data class RgbColor(val r: Int, val g: Int, val b: Int) {
    fun toArgbLong(alpha: Int = 255): Long {
        val a = alpha.coerceIn(0, 255).toLong()
        val rr = r.coerceIn(0, 255).toLong()
        val gg = g.coerceIn(0, 255).toLong()
        val bb = b.coerceIn(0, 255).toLong()
        return (a shl 24) or (rr shl 16) or (gg shl 8) or bb
    }

    /** Relative luminance (0.0 dark .. 1.0 bright) for accessible foreground text selection. */
    fun relativeLuminance(): Double {
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
    }

    fun preferDarkText(): Boolean = relativeLuminance() > 0.56
}

object RatingColorEngine {

    private val RED = RgbColor(0xE5, 0x39, 0x35)    // Rating 1.0
    private val ORANGE = RgbColor(0xFB, 0x8C, 0x00) // Rating 4.0
    private val YELLOW = RgbColor(0xFD, 0xD8, 0x35) // Rating 7.0
    private val GREEN = RgbColor(0x43, 0xA0, 0x47)  // Rating 10.0

    val NEUTRAL_UNRATED = RgbColor(0x3A, 0x3A, 0x3A)

    /**
     * Maps any rating in [1.0, 10.0] to a smoothly interpolated RGB color along
     * Red -> Orange -> Yellow -> Green. Out-of-range values are safely clamped.
     */
    fun colorForRating(rating: Double): RgbColor {
        val clamped = rating.coerceIn(1.0, 10.0)
        return when {
            clamped <= 4.0 -> lerp(RED, ORANGE, (clamped - 1.0) / 3.0)
            clamped <= 7.0 -> lerp(ORANGE, YELLOW, (clamped - 4.0) / 3.0)
            else -> lerp(YELLOW, GREEN, (clamped - 7.0) / 3.0)
        }
    }

    fun colorForRating(rating: Int): RgbColor = colorForRating(rating.toDouble())

    fun argbForRating(rating: Double?, alpha: Int = 255): Long {
        val rgb = if (rating == null) NEUTRAL_UNRATED else colorForRating(rating)
        return rgb.toArgbLong(alpha)
    }

    fun averageRating(ratings: Iterable<Int>): Double? {
        var sum = 0L
        var count = 0
        for (value in ratings) {
            if (value in 1..10) {
                sum += value
                count++
            }
        }
        return if (count == 0) null else sum.toDouble() / count
    }

    fun ratingDescriptor(rating: Double?): String {
        if (rating == null) return "Unrated"
        return when {
            rating < 2.5 -> "Tough"
            rating < 4.5 -> "Low"
            rating < 6.5 -> "Steady"
            rating < 8.5 -> "Strong"
            else -> "Peak"
        }
    }

    private fun lerp(start: RgbColor, end: RgbColor, t: Double): RgbColor {
        val f = t.coerceIn(0.0, 1.0)
        return RgbColor(
            r = (start.r + (end.r - start.r) * f).roundToInt().coerceIn(0, 255),
            g = (start.g + (end.g - start.g) * f).roundToInt().coerceIn(0, 255),
            b = (start.b + (end.b - start.b) * f).roundToInt().coerceIn(0, 255)
        )
    }
}
