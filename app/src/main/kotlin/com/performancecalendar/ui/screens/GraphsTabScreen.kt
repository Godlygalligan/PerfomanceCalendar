package com.performancecalendar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.domain.model.GraphSourceType
import com.performancecalendar.domain.model.GraphTimeframe
import com.performancecalendar.ui.PerformanceUiState
import com.performancecalendar.ui.components.GraphPeriodComparisonBanner
import com.performancecalendar.ui.components.PerformanceChartCanvas
import com.performancecalendar.ui.components.PeriodInsightsCard
import com.performancecalendar.ui.theme.WinDarkTokens

@Composable
fun GraphsTabScreen(
    state: PerformanceUiState,
    onSelectDayRating: () -> Unit,
    onSelectMetric: (Long) -> Unit,
    onSelectTimeframe: (GraphTimeframe) -> Unit,
    onStepWindow: (Int) -> Unit,
    onResetToToday: () -> Unit,
    onSelectChartStyle: (ChartStyle) -> Unit,
    onToggleMovingAverage: () -> Unit,
    onSaveGraph: (name: String, isRolling: Boolean) -> Unit,
    onExportPng: (GraphSeries, ChartStyle, Boolean) -> Unit,
    onExportCsv: (GraphSeries) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val series = state.activeGraphSeries

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WinDarkTokens.CanvasBg)
            .verticalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // --- Header ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.activeSavedGraphName ?: "Performance Graphs",
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.activeSavedGraphName != null) {
                        "Loaded saved graph · ${series.title}"
                    } else {
                        "Analyze daily ratings & custom metrics over time"
                    },
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 12.sp
                )
            }
        }

        // --- Metric / Source Selector (chips for <= 3 tracked metrics, dropdown for > 3) ---
        val totalTrackedMetrics = 1 + state.metrics.size
        if (totalTrackedMetrics > 3) {
            MetricDropdownSelector(
                state = state,
                onSelectDayRating = onSelectDayRating,
                onSelectMetric = onSelectMetric
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricChip(
                    label = "Day Rating (1–10)",
                    color = WinDarkTokens.Accent,
                    selected = state.graphSourceType == GraphSourceType.DAY_RATING,
                    onClick = onSelectDayRating
                )
                state.metrics.forEach { metric ->
                    val selected = state.graphSourceType == GraphSourceType.CUSTOM_METRIC &&
                        state.selectedMetricId == metric.id
                    MetricChip(
                        label = if (metric.unit.isBlank()) metric.name else "${metric.name} (${metric.unit})",
                        color = Color(metric.colorHex),
                        selected = selected,
                        onClick = { onSelectMetric(metric.id) }
                    )
                }
            }
        }

        // --- 5 Timeframe Pills: 1W, 1M, 3M, 6M, 1Y ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
                .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GraphTimeframe.entries.forEach { tf ->
                val active = state.graphTimeframe == tf
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) WinDarkTokens.AccentContainer else Color.Transparent)
                        .border(
                            width = if (active) 1.dp else 0.dp,
                            color = if (active) WinDarkTokens.Accent else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelectTimeframe(tf) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.shortLabel,
                        color = if (active) WinDarkTokens.Accent else WinDarkTokens.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // --- Main Chart Card ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
                .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Window navigator (< [Range Label] Today >)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onStepWindow(-1) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous timeframe",
                        tint = WinDarkTokens.TextPrimary
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = series.window.label,
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${series.timeframe.displayName} · ${series.stats.count} ${if (series.stats.count == 1) "entry" else "entries"}",
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 11.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onResetToToday) {
                        Text("Now", color = WinDarkTokens.Accent, fontSize = 11.sp)
                    }
                    IconButton(onClick = { onStepWindow(1) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next timeframe",
                            tint = WinDarkTokens.TextPrimary
                        )
                    }
                }
            }

            // Style + Trend controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartStyle.entries.forEach { style ->
                        val active = state.chartStyle == style
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) WinDarkTokens.SurfaceHover else WinDarkTokens.SurfaceMuted)
                                .border(
                                    1.dp,
                                    if (active) WinDarkTokens.Accent else WinDarkTokens.Border,
                                    RoundedCornerShape(5.dp)
                                )
                                .clickable { onSelectChartStyle(style) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = style.displayName,
                                color = if (active) WinDarkTokens.Accent else WinDarkTokens.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (state.showMovingAverage) WinDarkTokens.AccentContainer else WinDarkTokens.SurfaceMuted)
                        .border(
                            1.dp,
                            if (state.showMovingAverage) WinDarkTokens.Accent else WinDarkTokens.Border,
                            RoundedCornerShape(5.dp)
                        )
                        .clickable { onToggleMovingAverage() }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Trend Line",
                        color = if (state.showMovingAverage) WinDarkTokens.Accent else WinDarkTokens.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Interactive Compose Canvas chart
            PerformanceChartCanvas(
                series = series,
                chartStyle = state.chartStyle,
                showMovingAverage = state.showMovingAverage
            )
        }

        // --- Period-over-Period Comparison Insight ---
        GraphPeriodComparisonBanner(comparison = state.activeGraphComparison)

        // --- KPI Summary Strip ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatTile(
                label = "Average",
                value = series.stats.average?.let {
                    GraphAnalyticsEngine.formatValue(it, series.unit, series.isRatingScale)
                } ?: "—",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Latest",
                value = series.stats.latest?.let {
                    GraphAnalyticsEngine.formatValue(it, series.unit, series.isRatingScale)
                } ?: "—",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatTile(
                label = "Min / Max",
                value = if (series.stats.min != null && series.stats.max != null) {
                    "${GraphAnalyticsEngine.formatValue(series.stats.min, isRating = series.isRatingScale)} / ${
                        GraphAnalyticsEngine.formatValue(series.stats.max, series.unit, series.isRatingScale)
                    }"
                } else "—",
                modifier = Modifier.weight(1f)
            )
            val delta = series.stats.delta
            val deltaColor = when {
                delta == null -> WinDarkTokens.TextPrimary
                delta > 0 -> WinDarkTokens.Success
                delta < 0 -> WinDarkTokens.Danger
                else -> WinDarkTokens.TextSecondary
            }
            val deltaPrefix = if (delta != null && delta > 0) "+" else ""
            StatTile(
                label = "Change",
                value = delta?.let {
                    "$deltaPrefix${GraphAnalyticsEngine.formatValue(it, series.unit, series.isRatingScale)}"
                } ?: "—",
                valueColor = deltaColor,
                modifier = Modifier.weight(1f)
            )
        }

        // --- Save & Export Action Row ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { showSaveDialog = true },
                modifier = Modifier.weight(1.3f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WinDarkTokens.Accent,
                    contentColor = WinDarkTokens.OnAccent
                ),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Graph", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }

            OutlinedButton(
                onClick = { onExportPng(series, state.chartStyle, state.showMovingAverage) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Default.Image, contentDescription = null, tint = WinDarkTokens.TextPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("PNG", color = WinDarkTokens.TextPrimary, fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = { onExportCsv(series) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = WinDarkTokens.TextPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("CSV", color = WinDarkTokens.TextPrimary, fontSize = 12.sp)
            }
        }

        // --- All-Metrics Period Insights (Increases & Decreases for active window) ---
        PeriodInsightsCard(
            report = state.periodInsights,
            onInsightClick = { insight ->
                if (insight.metricId == null) {
                    onSelectDayRating()
                } else {
                    onSelectMetric(insight.metricId)
                }
            }
        )

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showSaveDialog) {
        SaveGraphDialog(
            suggestedName = "${series.title} – ${series.timeframe.shortLabel}",
            windowLabel = series.window.label,
            onDismiss = { showSaveDialog = false },
            onConfirm = { name, isRolling ->
                onSaveGraph(name, isRolling)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun MetricDropdownSelector(
    state: PerformanceUiState,
    onSelectDayRating: () -> Unit,
    onSelectMetric: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    val selectedMetric = if (state.graphSourceType == GraphSourceType.CUSTOM_METRIC) {
        state.metrics.find { it.id == state.selectedMetricId }
    } else {
        null
    }
    val activeLabel = if (selectedMetric == null) {
        "Day Rating (1–10)"
    } else if (selectedMetric.unit.isBlank()) {
        selectedMetric.name
    } else {
        "${selectedMetric.name} (${selectedMetric.unit})"
    }
    val activeColor = if (selectedMetric == null) WinDarkTokens.Accent else Color(selectedMetric.colorHex)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { anchorWidthPx = it.size.width }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(WinDarkTokens.Surface)
                .border(
                    width = 1.dp,
                    color = if (expanded) WinDarkTokens.Accent else WinDarkTokens.Border,
                    shape = RoundedCornerShape(8.dp)
                )
                .clickable { expanded = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(activeColor)
            )
            Text(
                text = activeLabel,
                color = WinDarkTokens.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = "Select metric",
                tint = WinDarkTokens.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        val menuModifier = if (anchorWidthPx > 0) {
            Modifier
                .width(with(density) { anchorWidthPx.toDp() })
                .background(WinDarkTokens.SurfaceElevated)
        } else {
            Modifier.background(WinDarkTokens.SurfaceElevated)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = menuModifier
        ) {
            val isDayRatingSelected = state.graphSourceType == GraphSourceType.DAY_RATING
            DropdownMenuItem(
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(WinDarkTokens.Accent)
                            )
                            Text(
                                text = "Day Rating (1–10)",
                                color = if (isDayRatingSelected) WinDarkTokens.Accent else WinDarkTokens.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isDayRatingSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                        if (isDayRatingSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = WinDarkTokens.Accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                onClick = {
                    expanded = false
                    onSelectDayRating()
                }
            )

            state.metrics.forEach { metric ->
                val isSelected = state.graphSourceType == GraphSourceType.CUSTOM_METRIC &&
                    state.selectedMetricId == metric.id
                val metricColor = Color(metric.colorHex)
                val label = if (metric.unit.isBlank()) metric.name else "${metric.name} (${metric.unit})"
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(metricColor)
                                )
                                Text(
                                    text = label,
                                    color = if (isSelected) metricColor else WinDarkTokens.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = metricColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectMetric(metric.id)
                    }
                )
            }
        }
    }
}

@Composable
private fun MetricChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) color.copy(alpha = 0.22f) else WinDarkTokens.Surface)
            .border(
                width = 1.dp,
                color = if (selected) color else WinDarkTokens.Border,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = if (selected) WinDarkTokens.TextPrimary else WinDarkTokens.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    valueColor: Color = WinDarkTokens.TextPrimary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, color = WinDarkTokens.TextSecondary, fontSize = 11.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SaveGraphDialog(
    suggestedName: String,
    windowLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(suggestedName) }
    var isRolling by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WinDarkTokens.SurfaceElevated,
        title = {
            Text("Save Graph", color = WinDarkTokens.TextPrimary, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Graph Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WinDarkTokens.Accent,
                        unfocusedBorderColor = WinDarkTokens.Border,
                        focusedTextColor = WinDarkTokens.TextPrimary,
                        unfocusedTextColor = WinDarkTokens.TextPrimary
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isRolling) "Rolling window (Live)" else "Pinned date window",
                            color = WinDarkTokens.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (isRolling) {
                                "Automatically updates to always show the latest period."
                            } else {
                                "Locked to $windowLabel."
                            },
                            color = WinDarkTokens.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = isRolling,
                        onCheckedChange = { isRolling = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = WinDarkTokens.OnAccent,
                            checkedTrackColor = WinDarkTokens.Accent
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, isRolling) },
                enabled = name.isNotBlank()
            ) {
                Text("Save", color = WinDarkTokens.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = WinDarkTokens.TextSecondary)
            }
        }
    )
}
