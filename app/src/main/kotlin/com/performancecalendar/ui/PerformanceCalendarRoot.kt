package com.performancecalendar.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Snackbar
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
import com.performancecalendar.domain.engine.CalendarGridEngine
import com.performancecalendar.domain.engine.ImportConflictStrategy
import com.performancecalendar.domain.engine.ImportPreview
import com.performancecalendar.domain.engine.ImportResultSummary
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
    var pendingImportPreview by remember { mutableStateOf<ImportPreview?>(null) }

    fun showImportResultSnackbar(summary: ImportResultSummary) {
        val parts = buildList {
            if (summary.appliedDayUpdates > 0) add("${summary.appliedDayUpdates} day ${if (summary.appliedDayUpdates == 1) "entry" else "entries"}")
            if (summary.appliedMetricLogs > 0) add("${summary.appliedMetricLogs} metric ${if (summary.appliedMetricLogs == 1) "log" else "logs"}")
            if (summary.createdMetricsCount > 0) add("${summary.createdMetricsCount} new ${if (summary.createdMetricsCount == 1) "metric" else "metrics"}")
        }
        val msg = if (parts.isEmpty()) {
            "CSV imported — your existing data already matched all entries"
        } else {
            "Imported ${parts.joinToString(", ")}"
        }
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val readResult = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not open the selected file.")
        }
        readResult.fold(
            onFailure = { err ->
                scope.launch {
                    snackbarHostState.showSnackbar("Failed to read CSV: ${err.message}")
                }
            },
            onSuccess = { text ->
                viewModel.prepareCsvImport(text).fold(
                    onFailure = { err ->
                        scope.launch {
                            snackbarHostState.showSnackbar(err.message ?: "Invalid CSV file")
                        }
                    },
                    onSuccess = { preview ->
                        if (preview.hasConflicts) {
                            pendingImportPreview = preview
                        } else {
                            viewModel.executeCsvImport(
                                preview = preview,
                                strategy = ImportConflictStrategy.PRIORITIZE_IMPORTED,
                                onComplete = ::showImportResultSnackbar
                            )
                        }
                    }
                )
            }
        )
    }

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
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = WinDarkTokens.SurfaceElevated,
                    contentColor = WinDarkTokens.TextPrimary,
                    actionColor = WinDarkTokens.Accent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .border(1.dp, WinDarkTokens.BorderStrong, RoundedCornerShape(8.dp))
                )
            }
        },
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
                                        "Import Data (CSV)",
                                        color = WinDarkTokens.TextPrimary,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    overflowExpanded = false
                                    csvPickerLauncher.launch(
                                        arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
                                    )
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

    pendingImportPreview?.let { preview ->
        CsvImportConflictDialog(
            preview = preview,
            onChoose = { strategy ->
                pendingImportPreview = null
                viewModel.executeCsvImport(
                    preview = preview,
                    strategy = strategy,
                    onComplete = ::showImportResultSnackbar
                )
            },
            onDismiss = { pendingImportPreview = null }
        )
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
private fun CsvImportConflictDialog(
    preview: ImportPreview,
    onChoose: (ImportConflictStrategy) -> Unit,
    onDismiss: () -> Unit
) {
    val conflictDetails = buildList {
        if (preview.ratingConflictsCount > 0) {
            add("${preview.ratingConflictsCount} day ${if (preview.ratingConflictsCount == 1) "rating" else "ratings"}")
        }
        if (preview.noteConflictsCount > 0) {
            add("${preview.noteConflictsCount} daily ${if (preview.noteConflictsCount == 1) "note" else "notes"}")
        }
        if (preview.metricLogConflictsCount > 0) {
            add("${preview.metricLogConflictsCount} metric ${if (preview.metricLogConflictsCount == 1) "entry" else "entries"}")
        }
    }.joinToString(", ")

    val sampleDatesText = if (preview.sampleConflictDates.isNotEmpty()) {
        val dates = preview.sampleConflictDates.joinToString(", ") { CalendarGridEngine.formatShortDate(it) }
        " (e.g. $dates)"
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WinDarkTokens.SurfaceElevated,
        title = {
            Text(
                text = "Imported Data Conflicts",
                color = WinDarkTokens.TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "The CSV file contains values that differ from data you already have saved: $conflictDetails$sampleDatesText.",
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 13.sp
                )
                Text(
                    text = "All non-overlapping dates and metrics will be added either way. For entries that overlap, which data should be prioritized?",
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 12.sp
                )

                // Option 1: Prioritize Current Data
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(WinDarkTokens.Surface)
                        .border(1.dp, WinDarkTokens.Accent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { onChoose(ImportConflictStrategy.PRIORITIZE_CURRENT) }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Prioritize Current Data (Keep existing)",
                        color = WinDarkTokens.Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Keep what is already saved in the app whenever dates overlap. Only fill in blank fields and new dates from the CSV.",
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 11.sp
                    )
                }

                // Option 2: Prioritize New CSV Data
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(WinDarkTokens.Surface)
                        .border(1.dp, WinDarkTokens.BorderStrong, RoundedCornerShape(8.dp))
                        .clickable { onChoose(ImportConflictStrategy.PRIORITIZE_IMPORTED) }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Prioritize New CSV Data (Overwrite existing)",
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Replace conflicting ratings, notes, and metric values with the imported CSV values. Non-conflicting app data stays untouched.",
                        color = WinDarkTokens.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = WinDarkTokens.TextSecondary)
            }
        }
    )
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
