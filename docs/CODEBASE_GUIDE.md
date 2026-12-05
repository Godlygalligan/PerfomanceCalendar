# Codebase Guide

Quick reference showing where to find every feature, screen, calculation engine, and persistence component in `app/src/main/kotlin/com/performancecalendar/`.

---

## Package Structure Overview

```text
app/src/main/kotlin/com/performancecalendar/
├── PerformanceCalendarApp.kt            # Application entry point & manual DI container
├── MainActivity.kt                      # Edge-to-edge dark Compose host Activity
├── domain/                              # 100% pure Kotlin (zero android.* imports)
│   ├── model/
│   │   └── Models.kt                    # DayEntry, MetricDefinition, MetricLog, SavedGraph, GraphSeries, MonthGridModel
│   ├── engine/
│   │   ├── RatingColorEngine.kt         # 1–10 Red->Orange->Yellow->Green interpolation & luminance contrast
│   │   ├── CalendarGridEngine.kt        # Monday-first month grids, week rows, week/month averages, date formatting
│   │   ├── GraphAnalyticsEngine.kt      # 1W/1M/3M/6M/1Y window resolution, sparse xFraction plotting, moving avg, stats
│   │   ├── InsightsEngine.kt            # Week/month increase & decrease insights, within-period delta, PR detection
│   │   ├── CsvExporter.kt               # RFC-4180 CSV generator for single graphs and full backups
│   │   └── CsvImporter.kt               # Pure Kotlin RFC-4180 CSV parser & conflict analyzer
│   └── repository/
│       └── CalendarRepository.kt        # Platform-agnostic storage contract
├── data/                                # Persistence implementations
│   ├── db/
│   │   ├── DatabaseSchema.kt            # SQL DDL tables, indexes, and Mon..Sun bitmask encoder/decoder
│   │   └── PerformanceDatabaseHelper.kt # Android SQLiteOpenHelper with foreign keys enabled
│   └── repository/
│       ├── SqliteCalendarRepository.kt  # Reactive SQLite-backed CalendarRepository + sample data seeder
│       └── InMemoryCalendarRepository.kt# In-memory implementation for previews and tests
├── platform/                            # Android-only platform integrations
│   └── GraphExporter.kt                 # 1200x740 dark-theme PNG renderer + CSV FileProvider share intents
└── ui/                                  # Jetpack Compose + Material 3 UI layer
    ├── theme/
    │   └── WindowsDarkTheme.kt          # Windows 11 Fluent dark tokens, color scheme & typography
    ├── components/
    │   ├── RatingColorUtils.kt          # Bridge from domain RgbColor to Compose Color
    │   ├── PeriodInsightsCard.kt        # Collapsible week/month insights card & Graphs comparison banner
    │   └── PerformanceChartCanvas.kt    # Pure Compose Canvas interactive Line/Bar chart & MiniSparklineCanvas
    ├── screens/
    │   ├── CalendarTabScreen.kt         # Month/Week grid, Wk/Mo average colour, 1–10 picker, notes, daily metrics
    │   ├── MetricsTabScreen.kt          # Create/edit/delete custom metrics & weekday schedules
    │   ├── GraphsTabScreen.kt           # Metric selector, 1W/1M/3M/6M/1Y pills, chart, KPIs, Save & Export
    │   └── SavedGraphsTabScreen.kt      # Saved graphs library with live sparklines, rename, reopen, export, delete
    ├── MainViewModel.kt                 # Reactive StateFlow combining DB flows + UI controls
    ├── PerformanceCalendarRoot.kt       # Top bar, overflow menu, Fluent tab strip, swipeable HorizontalPager
    └── Previews.kt                      # Compose @Preview entries for Android Studio / Compose Preview
```

---

## Where to Find Specific Functionality

| Feature | Primary File(s) |
|---|---|
| **Swipeable tabs** | `ui/PerformanceCalendarRoot.kt` (`HorizontalPager` + `FluentTabItem`) |
| **Windows dark theme colours** | `ui/theme/WindowsDarkTheme.kt` (`WinDarkTokens`) |
| **1–10 Red-Orange-Yellow-Green scale** | `domain/engine/RatingColorEngine.kt`, `ui/components/RatingColorUtils.kt` |
| **Month & Week calendar views** | `ui/screens/CalendarTabScreen.kt`, `domain/engine/CalendarGridEngine.kt` |
| **Weekly & Monthly average colour** | `CalendarGridEngine.buildMonthGrid()`, `PeriodAverageBanner`, `MonthWeekRow` (`Wk` column) |
| **Daily notes & 1–10 day rating UI** | `CalendarTabScreen.kt` (`SelectedDayInspectorCard`) |
| **Custom metrics & weekday scheduling** | `ui/screens/MetricsTabScreen.kt`, `DatabaseSchema.encodeScheduledDays()` |
| **Ad-hoc & scheduled metric logging** | `CalendarTabScreen.kt` (`DayMetricEntryRow` & "Log Any Metric" menu) |
| **Week & Month increase/decrease insights** | `domain/engine/InsightsEngine.kt`, `ui/components/PeriodInsightsCard.kt` |
| **1W / 1M / 3M / 6M / 1Y graph math** | `domain/engine/GraphAnalyticsEngine.kt` (`resolveWindow`, `stepAnchor`, `buildMetricSeries`) |
| **Interactive touch/drag chart drawing** | `ui/components/PerformanceChartCanvas.kt` |
| **Saving & naming graphs (Live / Pinned)** | `ui/screens/GraphsTabScreen.kt` (`SaveGraphDialog`), `MainViewModel.saveCurrentGraph()` |
| **Saved graphs list & sparklines** | `ui/screens/SavedGraphsTabScreen.kt`, `MiniSparklineCanvas` |
| **PNG & CSV export / Android Share Sheet** | `platform/GraphExporter.kt`, `domain/engine/CsvExporter.kt`, `res/xml/file_paths.xml` |
| **CSV import & conflict resolution** | `domain/engine/CsvImporter.kt`, `ui/PerformanceCalendarRoot.kt` (`⋮` menu & `CsvImportConflictDialog`) |
| **Sample 4-month demo data loader** | `SqliteCalendarRepository.seedSampleData()` (triggered via top-right `⋮` menu) |
| **Unit tests** | `app/src/test/kotlin/com/performancecalendar/` |
