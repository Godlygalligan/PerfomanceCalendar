package com.performancecalendar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.performancecalendar.domain.engine.CalendarGridEngine
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.ui.PerformanceUiState
import com.performancecalendar.ui.theme.WinDarkTokens
import kotlinx.datetime.DayOfWeek

@Composable
fun MetricsTabScreen(
    state: PerformanceUiState,
    onSaveMetric: (Long, String, String, Long, Set<DayOfWeek>) -> Unit,
    onDeleteMetric: (Long) -> Unit,
    onOpenMetricGraph: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingMetric by remember { mutableStateOf<MetricDefinition?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<MetricDefinition?>(null) }

    val logsByMetric = remember(state.allLogs) { state.allLogs.groupBy { it.metricId } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WinDarkTokens.CanvasBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Custom Metrics",
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Schedule metrics on specific weekdays or log ad-hoc on any day",
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 12.sp
                )
            }

            Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = WinDarkTokens.Accent,
                    contentColor = WinDarkTokens.OnAccent
                ),
                shape = RoundedCornerShape(6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }

        if (state.metrics.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
                    .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No metrics defined yet",
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Create metrics like \"Bench Press (kg)\" scheduled on Wednesday & Friday, or \"Sleep (hrs)\" daily. Their progress plots automatically across 1W, 1M, 3M, 6M, and 1Y graphs.",
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.metrics, key = { it.id }) { metric ->
                    val metricLogs = logsByMetric[metric.id].orEmpty()
                    MetricCard(
                        metric = metric,
                        logs = metricLogs,
                        onOpenGraph = { onOpenMetricGraph(metric.id) },
                        onEdit = { editingMetric = metric },
                        onDelete = { pendingDelete = metric }
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        MetricEditorDialog(
            initial = null,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, unit, colorHex, days ->
                onSaveMetric(0L, name, unit, colorHex, days)
                showCreateDialog = false
            }
        )
    }

    editingMetric?.let { metric ->
        MetricEditorDialog(
            initial = metric,
            onDismiss = { editingMetric = null },
            onConfirm = { name, unit, colorHex, days ->
                onSaveMetric(metric.id, name, unit, colorHex, days)
                editingMetric = null
            }
        )
    }

    pendingDelete?.let { metric ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = WinDarkTokens.SurfaceElevated,
            title = { Text("Delete \"${metric.name}\"?", color = WinDarkTokens.TextPrimary) },
            text = {
                Text(
                    "This will permanently delete all logged entries and saved graphs linked to ${metric.name}.",
                    color = WinDarkTokens.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteMetric(metric.id)
                    pendingDelete = null
                }) {
                    Text("Delete", color = WinDarkTokens.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = WinDarkTokens.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MetricCard(
    metric: MetricDefinition,
    logs: List<MetricLog>,
    onOpenGraph: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val latest = logs.maxByOrNull { it.date }
    val accent = Color(metric.colorHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent)
                )
                Column {
                    Text(
                        text = if (metric.unit.isBlank()) metric.name else "${metric.name} (${metric.unit})",
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (latest != null) {
                            "Latest: ${GraphAnalyticsEngine.formatValue(latest.value, metric.unit)} on ${CalendarGridEngine.formatShortDate(latest.date)} · ${logs.size} entries"
                        } else {
                            "No entries logged yet"
                        },
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenGraph, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = "View Graph", tint = accent)
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Metric", tint = WinDarkTokens.TextSecondary)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Metric", tint = WinDarkTokens.Danger)
                }
            }
        }

        // Scheduled weekdays strip (Mon..Sun)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarGridEngine.WEEK_DAYS_ORDERED.forEach { day ->
                val scheduled = metric.isScheduledOn(day)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (scheduled) accent.copy(alpha = 0.22f) else WinDarkTokens.SurfaceMuted)
                        .border(
                            1.dp,
                            if (scheduled) accent else WinDarkTokens.Border,
                            RoundedCornerShape(4.dp)
                        )
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = CalendarGridEngine.dayOfWeekShort(day).take(2),
                        color = if (scheduled) accent else WinDarkTokens.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = if (scheduled) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricEditorDialog(
    initial: MetricDefinition?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long, Set<DayOfWeek>) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: "") }
    var colorHex by remember {
        mutableLongStateOf(initial?.colorHex ?: MetricDefinition.DEFAULT_METRIC_COLORS.first())
    }
    var selectedDays by remember {
        mutableStateOf(initial?.scheduledDays ?: setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WinDarkTokens.SurfaceElevated,
        title = {
            Text(
                text = if (initial == null) "New Custom Metric" else "Edit Metric",
                color = WinDarkTokens.TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Metric Name") },
                    placeholder = { Text("e.g., Bench Press") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WinDarkTokens.Accent,
                        unfocusedBorderColor = WinDarkTokens.Border,
                        focusedTextColor = WinDarkTokens.TextPrimary,
                        unfocusedTextColor = WinDarkTokens.TextPrimary
                    )
                )

                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit (optional)") },
                    placeholder = { Text("e.g., kg, lbs, km, mins, hrs") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WinDarkTokens.Accent,
                        unfocusedBorderColor = WinDarkTokens.Border,
                        focusedTextColor = WinDarkTokens.TextPrimary,
                        unfocusedTextColor = WinDarkTokens.TextPrimary
                    )
                )

                // Scheduled weekdays picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Scheduled Days (you can still log ad-hoc on any day)",
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CalendarGridEngine.WEEK_DAYS_ORDERED.forEach { day ->
                            val active = day in selectedDays
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (active) Color(colorHex) else WinDarkTokens.SurfaceMuted)
                                    .border(1.dp, if (active) Color.White else WinDarkTokens.Border, RoundedCornerShape(5.dp))
                                    .clickable {
                                        selectedDays = if (active) selectedDays - day else selectedDays + day
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = CalendarGridEngine.dayOfWeekInitial(day),
                                    color = if (active) Color(0xFF101010) else WinDarkTokens.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Accent color picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Graph Colour", color = WinDarkTokens.TextSecondary, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricDefinition.DEFAULT_METRIC_COLORS.forEach { hex ->
                            val isSelected = hex == colorHex
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else WinDarkTokens.Border,
                                        shape = CircleShape
                                    )
                                    .clickable { colorHex = hex }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, unit, colorHex, selectedDays) },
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
