package com.performancecalendar.ui.components

import androidx.compose.ui.graphics.Color
import com.performancecalendar.domain.engine.RatingColorEngine
import com.performancecalendar.domain.engine.RgbColor

fun RgbColor.toComposeColor(alpha: Float = 1f): Color =
    Color(red = r / 255f, green = g / 255f, blue = b / 255f, alpha = alpha)

fun ratingComposeColor(rating: Double?, alpha: Float = 1f): Color {
    val rgb = if (rating == null) RatingColorEngine.NEUTRAL_UNRATED else RatingColorEngine.colorForRating(rating)
    return rgb.toComposeColor(alpha)
}

fun ratingComposeColor(rating: Int?, alpha: Float = 1f): Color =
    ratingComposeColor(rating?.toDouble(), alpha)

fun ratingContentColor(rating: Double?): Color {
    if (rating == null) return Color(0xFFF3F3F3)
    val rgb = RatingColorEngine.colorForRating(rating)
    return if (rgb.preferDarkText()) Color(0xFF141414) else Color(0xFFF7F7F7)
}
