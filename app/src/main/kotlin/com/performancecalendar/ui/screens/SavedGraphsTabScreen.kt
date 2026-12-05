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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.domain.model.SavedGraph
import com.performancecalendar.ui.PerformanceUiState
import com.performancecalendar.ui.SavedGraphItemUi
import com.performancecalendar.ui.components.MiniSparklineCanvas
import com.performancecalendar.ui.theme.WinDarkTokens

@Composable
fun SavedGraphsTabScreen(
    state: PerformanceUiState,
    onOpenSavedGraph: (SavedGraph) -> Unit,
    onRenameSavedGraph: (Long, String) -> Unit,
    onDeleteSavedGraph: (Long) -> Unit,
    onExportPng: (GraphSeries, ChartStyle, Boolean) -> Unit,
    onExportCsv: (GraphSeries) -> Unit,
    modifier: Modifier = Modifier
) {
    var renamingItem by remember { mutableStateOf<SavedGraph?>(null) }
    var deletingItem by remember { mutableStateOf<SavedGraph?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WinDarkTokens.CanvasBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column {
            Text(
                text = "Saved Graphs",
                color = WinDarkTokens.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Tap any saved graph to open it live, or export as PNG / CSV",
                color = WinDarkTokens.TextSecondary,
                fontSize = 12.sp
            )
        }

        if (state.savedGraphItems.isEmpty()) {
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
                        text = "No saved graphs yet",
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Swipe to Graphs, choose a metric and timeframe (1W, 1M, 3M, 6M, or 1Y), and tap \"Save Graph\" to keep a named view right here.",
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
                items(state.savedGraphItems, key = { it.savedGraph.id }) { item ->
                    SavedGraphCard(
                        item = item,
                        onOpen = { onOpenSavedGraph(item.savedGraph) },
                        onRename = { renamingItem = item.savedGraph },
                        onDelete = { deletingItem = item.savedGraph },
                        onExportPng = {
                            onExportPng(
                                item.series.copy(title = item.savedGraph.name),
                                item.savedGraph.chartStyle,
                                item.savedGraph.showMovingAverage
                            )
                        },
                        onExportCsv = {
                            onExportCsv(item.series.copy(title = item.savedGraph.name))
                        }
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    renamingItem?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            containerColor = WinDarkTokens.SurfaceElevated,
            title = { Text("Rename Saved Graph", color = WinDarkTokens.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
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
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameSavedGraph(target.id, draft)
                        renamingItem = null
                    },
                    enabled = draft.isNotBlank()
                ) {
                    Text("Save", color = WinDarkTokens.Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) {
                    Text("Cancel", color = WinDarkTokens.TextSecondary)
                }
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = WinDarkTokens.SurfaceElevated,
            title = { Text("Delete \"${target.name}\"?", color = WinDarkTokens.TextPrimary) },
            text = {
                Text(
                    "Your underlying calendar ratings and metric entries will remain intact.",
                    color = WinDarkTokens.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSavedGraph(target.id)
                    deletingItem = null
                }) {
                    Text("Delete", color = WinDarkTokens.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text("Cancel", color = WinDarkTokens.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SavedGraphCard(
    item: SavedGraphItemUi,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onExportPng: () -> Unit,
    onExportCsv: () -> Unit
) {
    val g = item.savedGraph
    val series = item.series
    val accent = Color(series.accentColorHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(WinDarkTokens.Surface)
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = g.name,
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.sourceLabel} · ${series.window.label}",
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BadgeChip(text = g.timeframe.shortLabel, color = accent)
                BadgeChip(
                    text = if (g.isRolling) "Live" else "Pinned",
                    color = WinDarkTokens.TextSecondary
                )
            }
        }

        MiniSparklineCanvas(
            series = series,
            chartStyle = g.chartStyle,
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val avgText = series.stats.average?.let {
                "Avg ${GraphAnalyticsEngine.formatValue(it, series.unit, series.isRatingScale)}"
            } ?: "No entries"
            Text(
                text = "$avgText · ${series.stats.count} pts",
                color = WinDarkTokens.TextSecondary,
                fontSize = 12.sp
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onExportPng, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Image, contentDescription = "Export PNG", tint = WinDarkTokens.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onExportCsv, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Download, contentDescription = "Export CSV", tint = WinDarkTokens.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRename, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Rename Graph", tint = WinDarkTokens.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Graph", tint = WinDarkTokens.Danger, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
