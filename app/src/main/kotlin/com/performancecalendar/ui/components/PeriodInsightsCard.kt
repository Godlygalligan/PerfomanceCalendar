package com.performancecalendar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.performancecalendar.domain.engine.MetricPeriodInsight
import com.performancecalendar.domain.engine.PeriodInsightsReport
import com.performancecalendar.domain.engine.TrendDirection
import com.performancecalendar.ui.theme.WinDarkTokens

/**
 * Collapsible Windows-dark card showing increases & decreases across Day Rating and
 * custom metrics for whichever Week or Month is currently displayed in the Calendar.
 */
@Composable
fun PeriodInsightsCard(
    report: PeriodInsightsReport,
    onInsightClick: (MetricPeriodInsight) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
    ) {
        // Header row (tap to expand/collapse)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.periodTitle,
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "vs ${report.previousWindow.label}",
                    color = WinDarkTokens.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (report.increasedCount > 0) {
                    CountTrendPill(
                        prefix = "▲",
                        count = report.increasedCount,
                        color = WinDarkTokens.Success
                    )
                }
                if (report.decreasedCount > 0) {
                    CountTrendPill(
                        prefix = "▼",
                        count = report.decreasedCount,
                        color = WinDarkTokens.Danger
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse insights" else "Expand insights",
                    tint = WinDarkTokens.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (expanded) {
            HorizontalDivider(color = WinDarkTokens.Border)

            if (!report.hasAnyInsights) {
                Text(
                    text = "Log day ratings or metrics in this ${if (report.isWeekly) "week" else "month"} to see increases and decreases automatically.",
                    color = WinDarkTokens.TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            } else {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    report.items.forEach { item ->
                        MetricInsightRow(
                            insight = item,
                            onClick = { onInsightClick(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricInsightRow(
    insight: MetricPeriodInsight,
    onClick: () -> Unit
) {
    val accent = Color(insight.accentColorHex)
    val trendColor = when (insight.direction) {
        TrendDirection.UP -> WinDarkTokens.Success
        TrendDirection.DOWN -> WinDarkTokens.Danger
        TrendDirection.NEW_DATA -> WinDarkTokens.Accent
        TrendDirection.STEADY, TrendDirection.NO_CURRENT_DATA -> WinDarkTokens.TextSecondary
    }
    val trendIcon = when (insight.direction) {
        TrendDirection.UP -> Icons.AutoMirrored.Filled.TrendingUp
        TrendDirection.DOWN -> Icons.AutoMirrored.Filled.TrendingDown
        else -> Icons.AutoMirrored.Filled.TrendingFlat
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(WinDarkTokens.SurfaceMuted)
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = insight.name,
                    color = WinDarkTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (insight.isAllTimeHigh) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0x33FCE100))
                            .border(1.dp, Color(0xFFFCE100), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "PR",
                            color = Color(0xFFFCE100),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                text = insight.summaryText,
                color = WinDarkTokens.TextSecondary,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = insight.currentAverage?.let {
                    GraphAnalyticsEngine.formatValue(it, insight.unit, insight.isRatingScale)
                } ?: "—",
                color = WinDarkTokens.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(trendColor.copy(alpha = 0.16f))
                    .border(1.dp, trendColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = trendIcon,
                    contentDescription = null,
                    tint = trendColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = formatCompactBadge(insight),
                    color = trendColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Compact previous-period callout banner shown on the Graphs tab.
 */
@Composable
fun GraphPeriodComparisonBanner(
    comparison: MetricPeriodInsight,
    modifier: Modifier = Modifier
) {
    val trendColor = when (comparison.direction) {
        TrendDirection.UP -> WinDarkTokens.Success
        TrendDirection.DOWN -> WinDarkTokens.Danger
        TrendDirection.NEW_DATA -> WinDarkTokens.Accent
        TrendDirection.STEADY, TrendDirection.NO_CURRENT_DATA -> WinDarkTokens.TextSecondary
    }
    val trendIcon = when (comparison.direction) {
        TrendDirection.UP -> Icons.AutoMirrored.Filled.TrendingUp
        TrendDirection.DOWN -> Icons.AutoMirrored.Filled.TrendingDown
        else -> Icons.AutoMirrored.Filled.TrendingFlat
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(WinDarkTokens.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, WinDarkTokens.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(trendColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = trendIcon,
                contentDescription = null,
                tint = trendColor,
                modifier = Modifier.size(17.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Period Insight",
                color = WinDarkTokens.TextSecondary,
                fontSize = 11.sp
            )
            Text(
                text = comparison.summaryText,
                color = WinDarkTokens.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CountTrendPill(prefix: String, count: Int, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = "$prefix $count",
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatCompactBadge(insight: MetricPeriodInsight): String {
    val pct = insight.periodDeltaPercent
    if (pct != null) {
        val sign = if (pct > 0) "+" else ""
        return "$sign${GraphAnalyticsEngine.formatOneDecimal(pct)}%"
    }
    val within = insight.withinPeriodDelta
    if (within != null) {
        val sign = if (within > 0) "+" else ""
        return "$sign${GraphAnalyticsEngine.formatValue(within, isRating = insight.isRatingScale)}"
    }
    return when (insight.direction) {
        TrendDirection.NEW_DATA -> "New"
        TrendDirection.NO_CURRENT_DATA -> "Missed"
        else -> "Steady"
    }
}
