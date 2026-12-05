package com.performancecalendar.platform

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.performancecalendar.domain.engine.CsvExporter
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.engine.RatingColorEngine
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.ui.components.computeYBounds
import java.io.File
import java.io.FileOutputStream

/**
 * Isolated Android platform exporter for sharing rendered dark-theme PNG charts
 * and RFC-4180 CSV datasets via Android's FileProvider + Share Sheet.
 *
 * Kept strictly inside `platform/` so all domain & Compose UI code stays platform-agnostic.
 */
object GraphExporter {

    fun shareGraphPng(
        context: Context,
        series: GraphSeries,
        chartStyle: ChartStyle,
        showMovingAverage: Boolean
    ): Result<File> = runCatching {
        val bitmap = renderSeriesBitmap(series, chartStyle, showMovingAverage)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = sanitizeFilename("${series.title}_${series.timeframe.shortLabel}")
        val file = File(exportsDir, "$safeName.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        launchShareIntent(context, file, "image/png", "Share Graph Image")
        file
    }

    fun shareGraphCsv(context: Context, series: GraphSeries): Result<File> = runCatching {
        val csv = CsvExporter.exportGraphSeries(series)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = sanitizeFilename("${series.title}_${series.timeframe.shortLabel}")
        val file = File(exportsDir, "$safeName.csv")
        file.writeText(csv)
        launchShareIntent(context, file, "text/csv", "Share Graph CSV")
        file
    }

    fun shareFullBackupCsv(
        context: Context,
        entries: List<DayEntry>,
        metrics: List<MetricDefinition>,
        logs: List<MetricLog>
    ): Result<File> = runCatching {
        val csv = CsvExporter.exportAllData(entries, metrics, logs)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportsDir, "performance_calendar_backup.csv")
        file.writeText(csv)
        launchShareIntent(context, file, "text/csv", "Export Performance Calendar CSV")
        file
    }

    private fun launchShareIntent(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderSeriesBitmap(
        series: GraphSeries,
        chartStyle: ChartStyle,
        showMovingAverage: Boolean
    ): Bitmap {
        val width = 1200
        val height = 740
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Windows dark canvas background
        canvas.drawColor(0xFF191919.toInt())

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF232323.toInt() }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF383838.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val cardRect = RectF(32f, 32f, width - 32f, height - 32f)
        canvas.drawRoundRect(cardRect, 18f, 18f, cardPaint)
        canvas.drawRoundRect(cardRect, 18f, 18f, borderPaint)

        // Header typography
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F3F3.toInt()
            textSize = 40f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA6A6A6.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(series.title, 72f, 102f, titlePaint)
        val avgSummary = series.stats.average?.let {
            "Avg ${GraphAnalyticsEngine.formatValue(it, series.unit, series.isRatingScale)}"
        } ?: "No data"
        canvas.drawText(
            "${series.timeframe.displayName}  ·  ${series.window.label}  ·  $avgSummary  (${series.stats.count} entries)",
            72f,
            142f,
            subPaint
        )

        val plotLeft = 140f
        val plotTop = 185f
        val plotRight = width - 76f
        val plotBottom = height - 108f
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        val plotBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1E1E.toInt() }
        canvas.drawRoundRect(RectF(plotLeft, plotTop, plotRight, plotBottom), 12f, 12f, plotBg)

        if (series.points.isEmpty()) {
            canvas.drawText("No entries recorded in this window.", plotLeft + 40f, plotTop + plotH / 2f, subPaint)
            return bitmap
        }

        val (yMin, yMax) = computeYBounds(series.points, series.isRatingScale)
        val ySpan = (yMax - yMin).coerceAtLeast(0.001)
        val accentInt = series.accentColorHex.toInt()

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF333333.toInt()
            strokeWidth = 1.5f
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8C8C8C.toInt()
            textSize = 22f
            textAlign = Paint.Align.RIGHT
        }

        // Y-axis grid & labels
        for (i in 0..4) {
            val frac = i / 4f
            val yVal = yMin + frac * ySpan
            val yPx = plotBottom - frac * plotH
            canvas.drawLine(plotLeft, yPx, plotRight, yPx, gridPaint)
            val txt = GraphAnalyticsEngine.formatValue(yVal, isRating = series.isRatingScale)
            canvas.drawText(txt, plotLeft - 14f, yPx + 7f, axisPaint)
        }

        // X-axis ticks
        val xLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF8C8C8C.toInt()
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        for (tick in series.xTicks) {
            val xPx = plotLeft + tick.xFraction.coerceIn(0f, 1f) * plotW
            canvas.drawLine(xPx, plotTop, xPx, plotBottom, gridPaint)
            canvas.drawText(tick.label, xPx, plotBottom + 36f, xLabelPaint)
        }

        fun xFor(f: Float) = plotLeft + f.coerceIn(0f, 1f) * plotW
        fun yFor(v: Double) = plotBottom - (((v - yMin) / ySpan).toFloat().coerceIn(0f, 1f) * plotH)

        when (chartStyle) {
            ChartStyle.BAR -> {
                val barW = (plotW / (series.points.size.coerceAtLeast(5) * 1.8f)).coerceIn(10f, 44f)
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (pt in series.points) {
                    val cx = xFor(pt.xFraction)
                    val topY = yFor(pt.value)
                    barPaint.color = if (series.isRatingScale) {
                        RatingColorEngine.argbForRating(pt.value).toInt()
                    } else {
                        accentInt
                    }
                    canvas.drawRoundRect(RectF(cx - barW / 2f, topY, cx + barW / 2f, plotBottom), 6f, 6f, barPaint)
                }
            }
            ChartStyle.LINE -> {
                if (series.points.size >= 2) {
                    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = accentInt
                        style = Paint.Style.STROKE
                        strokeWidth = 5f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    val path = Path()
                    series.points.forEachIndexed { idx, pt ->
                        val x = xFor(pt.xFraction)
                        val y = yFor(pt.value)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    canvas.drawPath(path, linePaint)
                }

                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1E1E.toInt() }
                for (pt in series.points) {
                    val x = xFor(pt.xFraction)
                    val y = yFor(pt.value)
                    dotPaint.color = if (series.isRatingScale) {
                        RatingColorEngine.argbForRating(pt.value).toInt()
                    } else {
                        accentInt
                    }
                    canvas.drawCircle(x, y, 10f, ringPaint)
                    canvas.drawCircle(x, y, 7f, dotPaint)
                }
            }
        }

        if (showMovingAverage && series.movingAveragePoints.size >= 2) {
            val trendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCF3F3F3.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 3f
                pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
            }
            val avgPath = Path()
            series.movingAveragePoints.forEachIndexed { idx, pt ->
                val x = xFor(pt.xFraction)
                val y = yFor(pt.value)
                if (idx == 0) avgPath.moveTo(x, y) else avgPath.lineTo(x, y)
            }
            canvas.drawPath(avgPath, trendPaint)
        }

        return bitmap
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "performance_graph" }
    }
}
