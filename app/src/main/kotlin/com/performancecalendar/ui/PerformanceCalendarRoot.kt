package com.performancecalendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.performancecalendar.domain.model.ChartStyle
import com.performancecalendar.domain.model.GraphSeries
import com.performancecalendar.platform.GraphExporter
import com.performancecalendar.ui.screens.CalendarTabScreen
import com.performancecalendar.ui.screens.GraphsTabScreen
import com.performancecalendar.ui.screens.MetricsTabScreen
import com.performancecalendar.ui.screens.SavedGraphsTabScreen
import com.performancecalendar.ui.theme.WinDarkTokens
import kotlinx.coroutines.launch

/**
 * Top-level swipeable application shell backed by Compose [HorizontalPager].
 * Users can swipe horizontally or tap the Windows-dark tab strip to move smoothly
 * between Calendar, Metrics, Graphs, and Saved Graphs.
 */
@Composable
fun PerformanceCalendarRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { AppTab.entries.size })

    var overflowExpanded by remember { mutableStateOf(false) }
    var confirmClearData by remember { mutableStateOf(false) }

    fun navigateToTab(tab: AppTab) {
        scope.launch { pagerState.animateScrollToPage(tab.ordinal) }
    }

    fun handleExportPng(series: GraphSeries, style: ChartStyle, showMovingAvg: Boolean) {
        val result = GraphExporter.shareGraphPng(context, series, style, showMovingAvg)
        scope.launch {
            snackbarHostState.showSnackbar(
                if (result.isSuccess) "Graph PNG ready to share" else "PNG export failed: ${result.exceptionOrNull()?.message}"
            )
        }
    }

    fun handleExportCsv(series: GraphSeries) {
        val result = GraphExporter.shareGraphCsv(context, series)
        scope.launch {
            snackbarHostState.showSnackbar(
                if (result.isSuccess) "Graph CSV ready to share" else "CSV export failed: ${result.exceptionOrNull()?.message}"
            )
        }
    }

    Scaffold(
        containerColor = WinDarkTokens.CanvasBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WinDarkTokens.Surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(WinDarkTokens.AccentContainer)
                                .border(1.dp, WinDarkTokens.Accent.copy(alpha = 0.65f), RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = WinDarkTokens.Accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "Performance Calendar",
                            color = WinDarkTokens.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { overflowExpanded = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Data options",
                                tint = WinDarkTokens.TextSecondary
                            )
                        }

                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false },
                            modifier = Modifier.background(WinDarkTokens.SurfaceElevated)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Load Sample Data (4 months)",
                                        color = WinDarkTokens.TextPrimary,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    viewModel.loadSampleData()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Loaded sample ratings, Bench Press (Wed/Fri), Running & Sleep data")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Export All Data (CSV)",
                                        color = WinDarkTokens.TextPrimary,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    val res = GraphExporter.shareFullBackupCsv(
                                        context,
                                        state.entriesByDate.values.toList(),
                                        state.metrics,
                                        state.allLogs
                                    )
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (res.isSuccess) "Full CSV backup ready" else "Backup export failed"
                                        )
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Clear All Data",
                                        color = WinDarkTokens.Danger,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    confirmClearData = true
                                }
                            )
                        }
                    }
                }

                // Fluent-style swipeable top tab strip with accent underline
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppTab.entries.forEachIndexed { index, tab ->
                        val selected = pagerState.currentPage == index
                        FluentTabItem(
                            label = tab.title,
                            icon = tabIcon(tab),
                            selected = selected,
                            onClick = { navigateToTab(tab) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider(color = WinDarkTokens.Border)
            }
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) { page ->
            when (AppTab.entries[page]) {
                AppTab.CALENDAR -> CalendarTabScreen(
                    state = state,
                    onSelectDate = viewModel::selectDate,
                    onJumpToToday = viewModel::jumpToToday,
                    onStepPeriod = viewModel::stepCalendarPeriod,
                    onSetViewMode = viewModel::setCalendarViewMode,
                    onToggleWeekAverages = viewModel::toggleWeekAverages,
                    onToggleMonthAverage = viewModel::toggleMonthAverage,
                    onRateDay = viewModel::updateDayRating,
                    onSaveNote = viewModel::updateDayNote,
                    onSaveMetricLog = viewModel::saveMetricLog,
                    onDeleteMetricLog = viewModel::deleteMetricLog,
                    onOpenMetricGraph = { metricId ->
                        viewModel.selectMetricGraph(metricId)
                        navigateToTab(AppTab.GRAPHS)
                    },
                    onGoToMetricsTab = { navigateToTab(AppTab.METRICS) }
                )

                AppTab.METRICS -> MetricsTabScreen(
                    state = state,
                    onSaveMetric = viewModel::saveMetric,
                    onDeleteMetric = viewModel::deleteMetric,
                    onOpenMetricGraph = { metricId ->
                        viewModel.selectMetricGraph(metricId)
                        navigateToTab(AppTab.GRAPHS)
                    }
                )

                AppTab.GRAPHS -> GraphsTabScreen(
                    state = state,
                    onSelectDayRating = viewModel::selectDayRatingGraph,
                    onSelectMetric = viewModel::selectMetricGraph,
                    onSelectTimeframe = viewModel::setGraphTimeframe,
                    onStepWindow = viewModel::stepGraphWindow,
                    onResetToToday = viewModel::resetGraphToToday,
                    onSelectChartStyle = viewModel::setChartStyle,
                    onToggleMovingAverage = viewModel::toggleMovingAverage,
                    onSaveGraph = { name, isRolling ->
                        viewModel.saveCurrentGraph(name, isRolling)
                        scope.launch {
                            snackbarHostState.showSnackbar("Saved graph \"$name\"")
                        }
                    },
                    onExportPng = ::handleExportPng,
                    onExportCsv = ::handleExportCsv
                )

                AppTab.SAVED -> SavedGraphsTabScreen(
                    state = state,
                    onOpenSavedGraph = { saved ->
                        viewModel.openSavedGraph(saved)
                        navigateToTab(AppTab.GRAPHS)
                    },
                    onRenameSavedGraph = viewModel::renameSavedGraph,
                    onDeleteSavedGraph = viewModel::deleteSavedGraph,
                    onExportPng = ::handleExportPng,
                    onExportCsv = ::handleExportCsv
                )
            }
        }
    }

    if (confirmClearData) {
        AlertDialog(
            onDismissRequest = { confirmClearData = false },
            containerColor = WinDarkTokens.SurfaceElevated,
            title = { Text("Clear all data?", color = WinDarkTokens.TextPrimary) },
            text = {
                Text(
                    "This deletes all daily ratings, notes, custom metrics, logs, and saved graphs.",
                    color = WinDarkTokens.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllData()
                    confirmClearData = false
                    scope.launch { snackbarHostState.showSnackbar("All data cleared") }
                }) {
                    Text("Clear All", color = WinDarkTokens.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearData = false }) {
                    Text("Cancel", color = WinDarkTokens.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun FluentTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
            .background(if (selected) WinDarkTokens.SurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) WinDarkTokens.Accent else WinDarkTokens.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (selected) WinDarkTokens.TextPrimary else WinDarkTokens.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) WinDarkTokens.Accent else Color.Transparent)
        )
    }
}

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.CALENDAR -> Icons.Default.CalendarMonth
    AppTab.METRICS -> Icons.Default.FitnessCenter
    AppTab.GRAPHS -> Icons.AutoMirrored.Filled.ShowChart
    AppTab.SAVED -> Icons.Default.Bookmarks
}
