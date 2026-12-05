package com.performancecalendar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.model.ChartPoint
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.ui.theme.WinDarkTokens
import kotlin.math.abs

/**
 * Pure Jetpack Compose `Canvas` chart component (zero Android View dependencies)
 * so it translates directly to Compose Multiplatform Desktop and Web later.
 *
 * Plots sparse or dense points at their exact calendar `xFraction` across the active
 * DateWindow, supports Line & Bar modes, optional 3-point moving average, and
 * interactive tap/drag crosshair inspection.
 */
@Composable
fun PerformanceChartCanvas(
    series: GraphSeries,
    chartStyle: ChartStyle,
    showMovingAverage: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    var selectedPoint by remember(series.title, series.window, series.points.size) {
        mutableStateOf<ChartPoint?>(null)
    }

    LaunchedEffect(series.title, series.window) {
        selectedPoint = null
    }

    val accentColor = Color(series.accentColorHex)

    Column(modifier = modifier.fillMaxWidth()) {
        // Inspection banner when user taps or drags over a point
        val inspected = selectedPoint
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (inspected != null) {
                val dotColor = if (series.isRatingScale) ratingComposeColor(inspected.value) else accentColor
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(dotColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = GraphAnalyticsEngine.formatValue(
                                inspected.value,
                                series.unit,
                                series.isRatingScale
                            ),
                            color = if (series.isRatingScale) ratingContentColor(inspected.value) else Color(0xFF101010),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = inspected.dateLabel + ", " + inspected.date.year,
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Text(
                    text = if (series.points.isEmpty()) {
                        "No entries recorded in this period"
                    } else {
                        "Tap or drag along the chart to inspect entries"
                    },
                    color = WinDarkTokens.TextMuted,
                    fontSize = 11.sp
                )
            }

            if (showMovingAverage && series.movingAveragePoints.size >= 2) {
                Text(
                    text = "--- 3-pt Trend",
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        if (series.points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(WinDarkTokens.SurfaceMuted, RoundedCornerShape(8.dp))
                    .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No data points in ${series.window.label}",
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Log entries on the Calendar tab or switch timeframe.",
                        color = WinDarkTokens.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
            return
        }

        // Compute Y bounds cleanly
        val (yMin, yMax) = remember(series.points, series.isRatingScale) {
            computeYBounds(series.points, series.isRatingScale)
        }
        val ySpan = (yMax - yMin).coerceAtLeast(0.001)

        val axisLabelStyle = TextStyle(
            color = WinDarkTokens.TextMuted,
            fontSize = 10.sp
        )

        var plotLeftPx by remember { mutableStateOf(0f) }
        var plotWidthPx by remember { mutableStateOf(1f) }

        fun selectNearest(touchX: Float) {
            if (series.points.isEmpty() || plotWidthPx <= 0f) return
            val clampedFraction = ((touchX - plotLeftPx) / plotWidthPx).coerceIn(0f, 1f)
            selectedPoint = series.points.minByOrNull { abs(it.xFraction - clampedFraction) }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .background(WinDarkTokens.SurfaceMuted, RoundedCornerShape(8.dp))
                .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
                .pointerInput(series.points) {
                    detectTapGestures { offset -> selectNearest(offset.x) }
                }
                .pointerInput(series.points) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> selectNearest(offset.x) },
                        onHorizontalDrag = { change, _ -> selectNearest(change.position.x) }
                    )
                }
                .padding(8.dp)
        ) {
            val leftPad = 44.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 14.dp.toPx()
            val bottomPad = 28.dp.toPx()

            val plotLeft = leftPad
            val plotRight = (size.width - rightPad).coerceAtLeast(plotLeft + 1f)
            val plotTop = topPad
            val plotBottom = (size.height - bottomPad).coerceAtLeast(plotTop + 1f)
            val plotW = plotRight - plotLeft
            val plotH = plotBottom - plotTop

            plotLeftPx = plotLeft
            plotWidthPx = plotW

            fun xFor(fraction: Float): Float = plotLeft + fraction.coerceIn(0f, 1f) * plotW
            fun yFor(value: Double): Float {
                val norm = ((value - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                return plotBottom - norm * plotH
            }

            // Horizontal gridlines & Y-axis ticks (5 steps)
            val ySteps = 4
            for (i in 0..ySteps) {
                val frac = i.toFloat() / ySteps.toFloat()
                val yVal = yMin + frac * ySpan
                val yPx = plotBottom - frac * plotH
                drawLine(
                    color = WinDarkTokens.Border.copy(alpha = 0.7f),
                    start = Offset(plotLeft, yPx),
                    end = Offset(plotRight, yPx),
                    strokeWidth = 1.dp.toPx()
                )
                val labelText = GraphAnalyticsEngine.formatValue(yVal, isRating = series.isRatingScale)
                val measured = textMeasurer.measure(labelText, axisLabelStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (plotLeft - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                        y = yPx - measured.size.height / 2f
                    )
                )
            }

            // X-axis tick labels
            for (tick in series.xTicks) {
                val xPx = xFor(tick.xFraction)
                drawLine(
                    color = WinDarkTokens.Border.copy(alpha = 0.45f),
                    start = Offset(xPx, plotTop),
                    end = Offset(xPx, plotBottom),
                    strokeWidth = 0.75.dp.toPx()
                )
                val measured = textMeasurer.measure(tick.label, axisLabelStyle)
                val textX = (xPx - measured.size.width / 2f)
                    .coerceIn(plotLeft, (plotRight - measured.size.width).coerceAtLeast(plotLeft))
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(x = textX, y = plotBottom + 7.dp.toPx())
                )
            }

            val mappedOffsets = series.points.map { Offset(xFor(it.xFraction), yFor(it.value)) }

            when (chartStyle) {
                ChartStyle.BAR -> {
                    val maxBarWidth = 22.dp.toPx()
                    val dynamicWidth = (plotW / (series.points.size.coerceAtLeast(5) * 1.8f))
                        .coerceIn(5.dp.toPx(), maxBarWidth)
                    series.points.forEachIndexed { idx, point ->
                        val pos = mappedOffsets[idx]
                        val barColor = if (series.isRatingScale) ratingComposeColor(point.value) else accentColor
                        val topY = pos.y
                        val barHeight = (plotBottom - topY).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color = barColor.copy(alpha = 0.88f),
                            topLeft = Offset(pos.x - dynamicWidth / 2f, topY),
                            size = Size(dynamicWidth, barHeight),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
                ChartStyle.LINE -> {
                    if (mappedOffsets.size >= 2) {
                        val areaPath = Path().apply {
                            moveTo(mappedOffsets.first().x, plotBottom)
                            mappedOffsets.forEach { lineTo(it.x, it.y) }
                            lineTo(mappedOffsets.last().x, plotBottom)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(accentColor.copy(alpha = 0.25f), Color.Transparent),
                                startY = plotTop,
                                endY = plotBottom
                            )
                        )

                        val linePath = Path().apply {
                            moveTo(mappedOffsets.first().x, mappedOffsets.first().y)
                            for (i in 1 until mappedOffsets.size) {
                                lineTo(mappedOffsets[i].x, mappedOffsets[i].y)
                            }
                        }
                        drawPath(
                            path = linePath,
                            color = accentColor,
                            style = Stroke(
                                width = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Data point nodes (smaller when dense, crisp when sparse like Wed/Fri bench press)
                    val radius = when {
                        series.points.size <= 20 -> 4.5.dp.toPx()
                        series.points.size <= 60 -> 3.2.dp.toPx()
                        else -> 2.2.dp.toPx()
                    }
                    series.points.forEachIndexed { idx, point ->
                        val pos = mappedOffsets[idx]
                        val dotColor = if (series.isRatingScale) ratingComposeColor(point.value) else accentColor
                        drawCircle(color = WinDarkTokens.SurfaceMuted, radius = radius + 1.5.dp.toPx(), center = pos)
                        drawCircle(color = dotColor, radius = radius, center = pos)
                    }
                }
            }

            // Optional 3-point moving average dashed overlay
            if (showMovingAverage && series.movingAveragePoints.size >= 2) {
                val avgPath = Path().apply {
                    series.movingAveragePoints.forEachIndexed { i, pt ->
                        val o = Offset(xFor(pt.xFraction), yFor(pt.value))
                        if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                    }
                }
                drawPath(
                    path = avgPath,
                    color = WinDarkTokens.TextPrimary.copy(alpha = 0.72f),
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                        cap = StrokeCap.Round
                    )
                )
            }

            // Active selection crosshair + highlight ring
            if (inspected != null) {
                val sx = xFor(inspected.xFraction)
                val sy = yFor(inspected.value)
                drawLine(
                    color = WinDarkTokens.Accent.copy(alpha = 0.65f),
                    start = Offset(sx, plotTop),
                    end = Offset(sx, plotBottom),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
                val highlightColor = if (series.isRatingScale) ratingComposeColor(inspected.value) else accentColor
                drawCircle(color = highlightColor.copy(alpha = 0.30f), radius = 10.dp.toPx(), center = Offset(sx, sy))
                drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(sx, sy))
                drawCircle(color = highlightColor, radius = 3.5.dp.toPx(), center = Offset(sx, sy))
            }
        }
    }
}

/**
 * Compact sparkline preview used inside Saved Graph cards.
 */
@Composable
fun MiniSparklineCanvas(
    series: GraphSeries,
    chartStyle: ChartStyle,
    modifier: Modifier = Modifier
) {
    val accent = Color(series.accentColorHex)
    Canvas(
        modifier = modifier
            .background(WinDarkTokens.SurfaceMuted, RoundedCornerShape(6.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        if (series.points.isEmpty()) return@Canvas
        val (yMin, yMax) = computeYBounds(series.points, series.isRatingScale)
        val ySpan = (yMax - yMin).coerceAtLeast(0.001)

        fun xFor(f: Float) = f.coerceIn(0f, 1f) * size.width
        fun yFor(v: Double) = size.height - (((v - yMin) / ySpan).toFloat().coerceIn(0f, 1f) * size.height)

        val offsets = series.points.map { Offset(xFor(it.xFraction), yFor(it.value)) }
        if (chartStyle == ChartStyle.BAR) {
            val w = (size.width / (series.points.size.coerceAtLeast(6) * 1.8f)).coerceIn(2.dp.toPx(), 8.dp.toPx())
            series.points.forEachIndexed { idx, pt ->
                val o = offsets[idx]
                val c = if (series.isRatingScale) ratingComposeColor(pt.value) else accent
                drawRoundRect(
                    color = c,
                    topLeft = Offset(o.x - w / 2f, o.y),
                    size = Size(w, (size.height - o.y).coerceAtLeast(2.dp.toPx())),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        } else {
            if (offsets.size >= 2) {
                val path = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    for (i in 1 until offsets.size) lineTo(offsets[i].x, offsets[i].y)
                }
                drawPath(
                    path = path,
                    color = accent,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            if (offsets.size <= 24) {
                series.points.forEachIndexed { idx, pt ->
                    val c = if (series.isRatingScale) ratingComposeColor(pt.value) else accent
                    drawCircle(color = c, radius = 2.4.dp.toPx(), center = offsets[idx])
                }
            }
        }
    }
}

internal fun computeYBounds(points: List<ChartPoint>, isRatingScale: Boolean): Pair<Double, Double> {
    if (isRatingScale) return 1.0 to 10.0
    if (points.isEmpty()) return 0.0 to 10.0
    val rawMin = points.minOf { it.value }
    val rawMax = points.maxOf { it.value }
    if (rawMin == rawMax) {
        val pad = if (rawMin == 0.0) 5.0 else kotlin.math.abs(rawMin) * 0.15
        return (rawMin - pad).coerceAtLeast(0.0) to (rawMax + pad)
    }
    val padding = (rawMax - rawMin) * 0.12
    val minBound = if (rawMin >= 0.0) (rawMin - padding).coerceAtLeast(0.0) else rawMin - padding
    val maxBound = rawMax + padding
    return minBound to maxBound
}
