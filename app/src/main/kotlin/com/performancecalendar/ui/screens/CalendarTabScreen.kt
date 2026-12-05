package com.performancecalendar.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.performancecalendar.domain.engine.CalendarGridEngine
import com.performancecalendar.domain.engine.GraphAnalyticsEngine
import com.performancecalendar.domain.engine.RatingColorEngine
import com.performancecalendar.domain.model.DayEntry
import com.performancecalendar.domain.model.MetricDefinition
import com.performancecalendar.domain.model.MetricLog
import com.performancecalendar.domain.model.WeekRowSummary
import com.performancecalendar.ui.CalendarViewMode
import com.performancecalendar.ui.PerformanceUiState
import com.performancecalendar.ui.components.ratingComposeColor
import com.performancecalendar.ui.components.ratingContentColor
import com.performancecalendar.ui.theme.WinDarkTokens
import kotlinx.datetime.LocalDate

@Composable
fun CalendarTabScreen(
    state: PerformanceUiState,
    onSelectDate: (LocalDate) -> Unit,
    onJumpToToday: () -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetViewMode: (CalendarViewMode) -> Unit,
    onToggleWeekAverages: () -> Unit,
    onToggleMonthAverage: () -> Unit,
    onRateDay: (LocalDate, Int?) -> Unit,
    onSaveNote: (LocalDate, String) -> Unit,
    onSaveMetricLog: (Long, LocalDate, Double) -> Unit,
    onDeleteMetricLog: (Long, LocalDate) -> Unit,
    onOpenMetricGraph: (Long) -> Unit,
    onGoToMetricsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WinDarkTokens.CanvasBg)
            .verticalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // --- Windows-style Calendar Header ---
        CalendarHeaderBar(
            state = state,
            onJumpToToday = onJumpToToday,
            onStepPeriod = onStepPeriod,
            onSetViewMode = onSetViewMode,
            onToggleWeekAverages = onToggleWeekAverages,
            onToggleMonthAverage = onToggleMonthAverage
        )

        // --- Period Average Colour Summary Banner ---
        val showBanner = when (state.calendarViewMode) {
            CalendarViewMode.MONTH -> state.showMonthAverage
            CalendarViewMode.WEEK -> state.showWeekAverages
        }
        if (showBanner) {
            val avg = if (state.calendarViewMode == CalendarViewMode.MONTH) {
                state.monthGrid.monthAverageRating
            } else {
                state.activeWeekSummary.averageRating
            }
            val count = if (state.calendarViewMode == CalendarViewMode.MONTH) {
                state.monthGrid.ratedDaysCount
            } else {
                state.activeWeekSummary.ratedDaysCount
            }
            val label = if (state.calendarViewMode == CalendarViewMode.MONTH) {
                "Month Average"
            } else {
                "Week Average"
            }
            PeriodAverageBanner(label = label, averageRating = avg, ratedDays = count)
        }

        // --- Calendar Grid Card (Month or Week) ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
                .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (state.calendarViewMode) {
                CalendarViewMode.MONTH -> {
                    WeekdayHeaderRow(showWeekAverageColumn = state.showWeekAverages)
                    state.monthGrid.weeks.forEach { week ->
                        MonthWeekRow(
                            week = week,
                            displayedMonth = state.displayedMonth,
                            selectedDate = state.selectedDate,
                            today = state.today,
                            showWeekAverage = state.showWeekAverages,
                            entriesByDate = state.entriesByDate,
                            logsByDate = state.logsByDate,
                            metrics = state.metrics,
                            onSelectDate = onSelectDate
                        )
                    }
                }
                CalendarViewMode.WEEK -> {
                    ExpandedWeekView(
                        week = state.activeWeekSummary,
                        selectedDate = state.selectedDate,
                        today = state.today,
                        entriesByDate = state.entriesByDate,
                        logsByDate = state.logsByDate,
                        metrics = state.metrics,
                        onSelectDate = onSelectDate
                    )
                }
            }
        }

        // --- Selected Day Inspector (Rating 1-10, Notes, Day Metrics) ---
        SelectedDayInspectorCard(
            date = state.selectedDate,
            entry = state.entriesByDate[state.selectedDate],
            metrics = state.metrics,
            logsForDay = state.logsByDate[state.selectedDate].orEmpty(),
            onRateDay = { rating -> onRateDay(state.selectedDate, rating) },
            onSaveNote = { note -> onSaveNote(state.selectedDate, note) },
            onSaveMetricLog = { metricId, value -> onSaveMetricLog(metricId, state.selectedDate, value) },
            onDeleteMetricLog = { metricId -> onDeleteMetricLog(metricId, state.selectedDate) },
            onOpenMetricGraph = onOpenMetricGraph,
            onGoToMetricsTab = onGoToMetricsTab
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CalendarHeaderBar(
    state: PerformanceUiState,
    onJumpToToday: () -> Unit,
    onStepPeriod: (Int) -> Unit,
    onSetViewMode: (CalendarViewMode) -> Unit,
    onToggleWeekAverages: () -> Unit,
    onToggleMonthAverage: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (state.calendarViewMode == CalendarViewMode.MONTH) {
                        CalendarGridEngine.formatMonthYear(state.displayedYear, state.displayedMonth)
                    } else {
                        CalendarGridEngine.formatDateRange(
                            state.activeWeekSummary.weekStartDate,
                            state.activeWeekSummary.weekEndDate
                        )
                    },
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(WinDarkTokens.SurfaceElevated)
                        .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(6.dp))
                        .clickable { onJumpToToday() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Today",
                        color = WinDarkTokens.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                IconButton(onClick = { onStepPeriod(-1) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous period",
                        tint = WinDarkTokens.TextPrimary
                    )
                }
                IconButton(onClick = { onStepPeriod(1) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next period",
                        tint = WinDarkTokens.TextPrimary
                    )
                }
            }
        }

        // View mode + Week/Month average colour toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .background(WinDarkTokens.Surface, RoundedCornerShape(6.dp))
                    .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(6.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SegmentedOption(
                    label = "Month",
                    selected = state.calendarViewMode == CalendarViewMode.MONTH,
                    onClick = { onSetViewMode(CalendarViewMode.MONTH) }
                )
                SegmentedOption(
                    label = "Week",
                    selected = state.calendarViewMode == CalendarViewMode.WEEK,
                    onClick = { onSetViewMode(CalendarViewMode.WEEK) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TogglePill(
                    label = "Wk Avg",
                    active = state.showWeekAverages,
                    onClick = onToggleWeekAverages
                )
                if (state.calendarViewMode == CalendarViewMode.MONTH) {
                    TogglePill(
                        label = "Mo Avg",
                        active = state.showMonthAverage,
                        onClick = onToggleMonthAverage
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentedOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) WinDarkTokens.SurfaceHover else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) WinDarkTokens.Accent else WinDarkTokens.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun TogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) WinDarkTokens.AccentContainer else WinDarkTokens.Surface)
            .border(
                1.dp,
                if (active) WinDarkTokens.Accent.copy(alpha = 0.65f) else WinDarkTokens.Border,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (active) WinDarkTokens.Accent else WinDarkTokens.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PeriodAverageBanner(
    label: String,
    averageRating: Double?,
    ratedDays: Int
) {
    val bgColor = ratingComposeColor(averageRating)
    val fgColor = ratingContentColor(averageRating)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = label,
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (averageRating != null) {
                        "${RatingColorEngine.ratingDescriptor(averageRating)} · $ratedDays rated ${if (ratedDays == 1) "day" else "days"}"
                    } else {
                        "No days rated yet"
                    },
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(bgColor)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (averageRating != null) {
                        "${GraphAnalyticsEngine.formatOneDecimal(averageRating)} / 10"
                    } else {
                        "—"
                    },
                    color = fgColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Red -> Orange -> Yellow -> Green legend bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            ratingComposeColor(1),
                            ratingComposeColor(4),
                            ratingComposeColor(7),
                            ratingComposeColor(10)
                        )
                    )
                )
        )
    }
}

@Composable
private fun WeekdayHeaderRow(showWeekAverageColumn: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        CalendarGridEngine.WEEK_DAYS_ORDERED.forEach { day ->
            Text(
                text = CalendarGridEngine.dayOfWeekShort(day).take(2),
                color = WinDarkTokens.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
        if (showWeekAverageColumn) {
            Text(
                text = "Wk",
                color = WinDarkTokens.Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(38.dp)
            )
        }
    }
}

@Composable
private fun MonthWeekRow(
    week: WeekRowSummary,
    displayedMonth: kotlinx.datetime.Month,
    selectedDate: LocalDate,
    today: LocalDate,
    showWeekAverage: Boolean,
    entriesByDate: Map<LocalDate, DayEntry>,
    logsByDate: Map<LocalDate, List<MetricLog>>,
    metrics: List<MetricDefinition>,
    onSelectDate: (LocalDate) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        week.days.forEach { date ->
            val inMonth = date.month == displayedMonth
            val entry = entriesByDate[date]
            val dayLogs = logsByDate[date].orEmpty()
            val hasScheduled = metrics.any { it.isScheduledOn(date.dayOfWeek) }
            DayCell(
                date = date,
                inCurrentMonth = inMonth,
                isSelected = date == selectedDate,
                isToday = date == today,
                entry = entry,
                loggedMetricsCount = dayLogs.size,
                hasScheduledMetrics = hasScheduled,
                onClick = { onSelectDate(date) },
                modifier = Modifier.weight(1f)
            )
        }

        if (showWeekAverage) {
            val avg = week.averageRating
            val bg = if (avg != null) ratingComposeColor(avg) else WinDarkTokens.SurfaceMuted
            val fg = if (avg != null) ratingContentColor(avg) else WinDarkTokens.TextMuted
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (avg != null) GraphAnalyticsEngine.formatOneDecimal(avg) else "—",
                    color = fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inCurrentMonth: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    entry: DayEntry?,
    loggedMetricsCount: Int,
    hasScheduledMetrics: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rating = entry?.rating
    val ratingColor = if (rating != null) ratingComposeColor(rating) else Color.Transparent
    val baseBg = when {
        rating != null -> ratingColor.copy(alpha = if (inCurrentMonth) 0.24f else 0.11f)
        inCurrentMonth -> WinDarkTokens.SurfaceElevated.copy(alpha = 0.72f)
        else -> WinDarkTokens.SurfaceMuted
    }
    val borderColor = when {
        isSelected -> WinDarkTokens.Accent
        isToday -> WinDarkTokens.Accent.copy(alpha = 0.55f)
        else -> WinDarkTokens.Border.copy(alpha = 0.65f)
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(baseBg)
            .border(
                width = if (isSelected) 1.75.dp else 0.75.dp,
                color = borderColor,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(3.dp)
    ) {
        // Day number top-left (with Fluent Today highlight circle)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (isToday) WinDarkTokens.Accent else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                color = when {
                    isToday -> WinDarkTokens.OnAccent
                    inCurrentMonth -> WinDarkTokens.TextPrimary
                    else -> WinDarkTokens.TextMuted
                },
                fontSize = 11.sp,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium
            )
        }

        // Tiny rating score badge top-right
        if (rating != null) {
            Text(
                text = rating.toString(),
                color = ratingColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 1.dp)
            )
        }

        // Bottom indicators: note + metric dots + color bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!entry?.note.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(WinDarkTokens.TextPrimary)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }
                if (loggedMetricsCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(WinDarkTokens.Accent)
                    )
                } else if (hasScheduledMetrics && inCurrentMonth) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .border(0.8.dp, WinDarkTokens.Accent.copy(alpha = 0.65f), CircleShape)
                    )
                }
            }

            if (rating != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ratingColor.copy(alpha = if (inCurrentMonth) 0.95f else 0.45f))
                )
            }
        }
    }
}

@Composable
private fun ExpandedWeekView(
    week: WeekRowSummary,
    selectedDate: LocalDate,
    today: LocalDate,
    entriesByDate: Map<LocalDate, DayEntry>,
    logsByDate: Map<LocalDate, List<MetricLog>>,
    metrics: List<MetricDefinition>,
    onSelectDate: (LocalDate) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        week.days.forEach { date ->
            val entry = entriesByDate[date]
            val rating = entry?.rating
            val isSelected = date == selectedDate
            val isToday = date == today
            val dayLogs = logsByDate[date].orEmpty()
            val ratingColor = if (rating != null) ratingComposeColor(rating) else WinDarkTokens.Border

            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(104.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (rating != null) ratingColor.copy(alpha = 0.22f) else WinDarkTokens.SurfaceElevated
                    )
                    .border(
                        width = if (isSelected) 1.75.dp else 0.75.dp,
                        color = if (isSelected) WinDarkTokens.Accent else WinDarkTokens.Border,
                        shape = RoundedCornerShape(7.dp)
                    )
                    .clickable { onSelectDate(date) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = CalendarGridEngine.dayOfWeekShort(date.dayOfWeek),
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isToday) WinDarkTokens.Accent else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = date.dayOfMonth.toString(),
                        color = if (isToday) WinDarkTokens.OnAccent else WinDarkTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (rating != null) ratingColor else WinDarkTokens.SurfaceMuted)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = rating?.toString() ?: "—",
                        color = if (rating != null) ratingContentColor(rating.toDouble()) else WinDarkTokens.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!entry?.note.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "Has note",
                            tint = WinDarkTokens.TextSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    if (dayLogs.isNotEmpty()) {
                        Text(
                            text = "${dayLogs.size}m",
                            color = WinDarkTokens.Accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (metrics.any { it.isScheduledOn(date.dayOfWeek) }) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .border(1.dp, WinDarkTokens.Accent.copy(alpha = 0.65f), CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedDayInspectorCard(
    date: LocalDate,
    entry: DayEntry?,
    metrics: List<MetricDefinition>,
    logsForDay: List<MetricLog>,
    onRateDay: (Int?) -> Unit,
    onSaveNote: (String) -> Unit,
    onSaveMetricLog: (Long, Double) -> Unit,
    onDeleteMetricLog: (Long) -> Unit,
    onOpenMetricGraph: (Long) -> Unit,
    onGoToMetricsTab: () -> Unit
) {
    var noteDraft by remember(date, entry?.note) { mutableStateOf(entry?.note ?: "") }
    var noteDirty by remember(date, entry?.note) { mutableStateOf(false) }
    var addMetricMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(date, entry?.note) {
        noteDraft = entry?.note ?: ""
        noteDirty = false
    }

    val logsByMetricId = remember(logsForDay) { logsForDay.associateBy { it.metricId } }
    val relevantMetrics = remember(metrics, date, logsByMetricId) {
        metrics.filter { it.isScheduledOn(date.dayOfWeek) || logsByMetricId.containsKey(it.id) }
    }
    val otherMetrics = remember(metrics, relevantMetrics) {
        val shownIds = relevantMetrics.map { it.id }.toSet()
        metrics.filterNot { it.id in shownIds }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Date heading + active rating badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = CalendarGridEngine.formatFullDate(date),
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (entry?.rating != null) {
                        "Rated ${entry.rating}/10 · ${RatingColorEngine.ratingDescriptor(entry.rating.toDouble())}"
                    } else {
                        "Tap 1–10 below to rate this day"
                    },
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 12.sp
                )
            }
            if (entry?.rating != null) {
                TextButton(
                    onClick = { onRateDay(null) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Clear", color = WinDarkTokens.TextSecondary, fontSize = 12.sp)
                }
            }
        }

        // --- 1-10 Colour-Coded Rating Selector ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (score in 1..10) {
                val selected = entry?.rating == score
                val color = ratingComposeColor(score)
                val contentCol = ratingContentColor(score.toDouble())
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(0.95f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) color else color.copy(alpha = 0.20f))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) Color.White else color.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(5.dp)
                        )
                        .clickable { onRateDay(if (selected) null else score) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = score.toString(),
                        color = if (selected) contentCol else WinDarkTokens.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                    )
                }
            }
        }

        HorizontalDivider(color = WinDarkTokens.Border)

        // --- Daily Note ---
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Day Note",
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (noteDirty) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(WinDarkTokens.Accent)
                            .clickable {
                                onSaveNote(noteDraft)
                                noteDirty = false
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Save Note",
                            color = WinDarkTokens.OnAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = noteDraft,
                onValueChange = {
                    noteDraft = it
                    noteDirty = it != (entry?.note ?: "")
                },
                placeholder = {
                    Text(
                        text = "How did today go? Wins, energy, training notes...",
                        color = WinDarkTokens.TextMuted,
                        fontSize = 13.sp
                    )
                },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WinDarkTokens.Accent,
                    unfocusedBorderColor = WinDarkTokens.Border,
                    focusedContainerColor = WinDarkTokens.SurfaceMuted,
                    unfocusedContainerColor = WinDarkTokens.SurfaceMuted,
                    focusedTextColor = WinDarkTokens.TextPrimary,
                    unfocusedTextColor = WinDarkTokens.TextPrimary,
                    cursorColor = WinDarkTokens.Accent
                ),
                shape = RoundedCornerShape(6.dp)
            )
        }

        HorizontalDivider(color = WinDarkTokens.Border)

        // --- Day Metrics (Scheduled + Ad-hoc) ---
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Metrics for ${CalendarGridEngine.dayOfWeekShort(date.dayOfWeek)}",
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(WinDarkTokens.SurfaceElevated)
                            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(5.dp))
                            .clickable {
                                if (metrics.isEmpty()) onGoToMetricsTab() else addMetricMenuExpanded = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Log metric",
                            tint = WinDarkTokens.Accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (metrics.isEmpty()) "Create Metric" else "Log Any Metric",
                            color = WinDarkTokens.Accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    DropdownMenu(
                        expanded = addMetricMenuExpanded,
                        onDismissRequest = { addMetricMenuExpanded = false },
                        modifier = Modifier.background(WinDarkTokens.SurfaceElevated)
                    ) {
                        if (otherMetrics.isEmpty()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Manage Metrics...",
                                        color = WinDarkTokens.Accent,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {
                                    addMetricMenuExpanded = false
                                    onGoToMetricsTab()
                                }
                            )
                        } else {
                            otherMetrics.forEach { metric ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (metric.unit.isBlank()) metric.name else "${metric.name} (${metric.unit})",
                                            color = WinDarkTokens.TextPrimary,
                                            fontSize = 13.sp
                                        )
                                    },
                                    onClick = {
                                        addMetricMenuExpanded = false
                                        onSaveMetricLog(metric.id, 0.0)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (relevantMetrics.isEmpty()) {
                Text(
                    text = if (metrics.isEmpty()) {
                        "No custom metrics yet. Swipe to Metrics to set up stats like Bench Press on Wed & Fri."
                    } else {
                        "No metrics scheduled for ${CalendarGridEngine.dayOfWeekShort(date.dayOfWeek)}. Use \"Log Any Metric\" above for ad-hoc tracking."
                    },
                    color = WinDarkTokens.TextMuted,
                    fontSize = 12.sp
                )
            } else {
                relevantMetrics.forEach { metric ->
                    DayMetricEntryRow(
                        metric = metric,
                        existingLog = logsByMetricId[metric.id],
                        date = date,
                        onSave = { value -> onSaveMetricLog(metric.id, value) },
                        onDelete = { onDeleteMetricLog(metric.id) },
                        onOpenGraph = { onOpenMetricGraph(metric.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DayMetricEntryRow(
    metric: MetricDefinition,
    existingLog: MetricLog?,
    date: LocalDate,
    onSave: (Double) -> Unit,
    onDelete: () -> Unit,
    onOpenGraph: () -> Unit
) {
    val initialText = remember(metric.id, date, existingLog?.value) {
        existingLog?.value?.let { v ->
            if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
        } ?: ""
    }
    var inputText by remember(metric.id, date, existingLog?.value) { mutableStateOf(initialText) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(WinDarkTokens.SurfaceMuted, RoundedCornerShape(6.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(metric.colorHex))
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = metric.name,
                color = WinDarkTokens.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    if (metric.unit.isNotBlank()) append(metric.unit)
                    if (metric.isScheduledOn(date.dayOfWeek)) {
                        if (isNotEmpty()) append(" · ")
                        append("Scheduled")
                    } else {
                        if (isNotEmpty()) append(" · ")
                        append("Ad-hoc")
                    }
                },
                color = WinDarkTokens.TextMuted,
                fontSize = 11.sp
            )
        }

        OutlinedTextField(
            value = inputText,
            onValueChange = { raw ->
                val filtered = raw.filter { it.isDigit() || it == '.' || it == '-' }
                inputText = filtered
            },
            placeholder = { Text("0", color = WinDarkTokens.TextMuted, fontSize = 13.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(86.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = WinDarkTokens.Accent,
                unfocusedBorderColor = WinDarkTokens.Border,
                focusedContainerColor = WinDarkTokens.Surface,
                unfocusedContainerColor = WinDarkTokens.Surface,
                focusedTextColor = WinDarkTokens.TextPrimary,
                unfocusedTextColor = WinDarkTokens.TextPrimary
            ),
            shape = RoundedCornerShape(6.dp)
        )

        val parsed = inputText.toDoubleOrNull()
        IconButton(
            onClick = { if (parsed != null) onSave(parsed) },
            enabled = parsed != null,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Save metric value",
                tint = if (parsed != null) WinDarkTokens.Success else WinDarkTokens.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        if (existingLog != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear logged value",
                    tint = WinDarkTokens.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        IconButton(
            onClick = onOpenGraph,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ShowChart,
                contentDescription = "View graph for ${metric.name}",
                tint = Color(metric.colorHex),
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
