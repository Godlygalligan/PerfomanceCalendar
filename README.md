# Performance Calendar

A dark-themed Android calendar and performance-tracking app written in **Kotlin** with **Jetpack Compose** and **Material 3**, architected from day one for clean future expansion to **Desktop** and **Web** via **Compose Multiplatform**.

## Key Features

- **Windows-Style Dark Theme Calendar**:
  - High-contrast Windows 11 Fluent dark aesthetic (`#191919` canvas, `#232323` surface cards, `#383838` hairline grid borders, `#60CDFF` accent).
  - Switch between **Month** and **Week** views, with quick **Today** navigation.
  - **Daily Notes** attached to any date.
  - **1–10 Day Rating Scale** with smooth colour coding from **Red (1) → Orange (4) → Yellow (7) → Green (10)**.
  - **Weekly & Monthly Average Colour**: toggleable per-week average colour column beside every calendar week row, plus a live monthly/weekly average banner with interpolated colour badge.
- **Custom Day Metrics**:
  - Define any numeric metric (e.g., *Bench Press (kg)*, *Running Distance (km)*, *Sleep (hrs)*) with custom accent colour and unit.
  - Schedule metrics on specific days of the week (e.g., *Wednesday & Friday* for Bench Press) while still supporting ad-hoc logging on any date.
- **Multi-Timeframe Interactive Graphs**:
  - Plot either **Day Ratings (1–10)** or any **Custom Metric** across **5 timeframes**: **Weekly (`1W`)**, **Monthly (`1M`)**, **3-Monthly (`3M`)**, **6-Monthly (`6M`)**, and **Yearly (`1Y`)**.
  - **Sparse-day support**: metrics logged only on selected days (e.g., Wed & Fri) plot at their exact calendar positions along monthly, quarterly, half-year, and yearly timelines.
  - Interactive tap/drag crosshair inspection, **Line** and **Bar** chart modes, optional **3-point Trend Line**, and KPI summary tiles (Average, Latest, Min/Max, Change).
- **Saved & Exportable Graphs**:
  - Save any graph configuration inside the app under a custom name as either a **Live (Rolling)** window or a **Pinned** date range.
  - Browse saved graphs with live sparkline previews, rename/delete them, tap to reopen live, or export any graph as a **PNG image** or **CSV dataset**.
- **Period Increase/Decrease Insights (Graphs Tab)**:
  - Automatically compares the active graph timeframe (**Week**, **Month**, **3M**, **6M**, or **1Y**) against the preceding period across Day Rating and all custom metrics (absolute & percentage increases/decreases, within-period progression, and all-time PR badges).
  - Tapping any insight switches the active chart straight to that metric, keeping the Calendar screen clean and focused on logging.
- **Swipeable Tab Navigation**:
  - Smooth horizontal swiping (`HorizontalPager`) and top Fluent tab bar across **Calendar**, **Metrics**, **Graphs**, and **Saved**.
- **Backup, Restore & Demo Data**:
  - Open the discrete top-right overflow menu (`⋮`) to **Export All Data (CSV)**, **Import Data (CSV)** (with conflict detection prompting whether to prioritize current or imported data), or **Load Sample Data (4 months)**.

## Documentation

- [Design Choices & Desktop/Web Portability](docs/DESIGN_CHOICES.md) — UI stack rationale, Compose Multiplatform migration path, colour math, sparse charting design, and architecture decisions.
- [Codebase Guide](docs/CODEBASE_GUIDE.md) — Exact map of where every feature, screen, engine, and data layer lives.
- [Storage & Export Schema](docs/STORAGE_SCHEMA.md) — SQLite database tables, constraints, indexes, weekday bitmasks, and PNG/CSV export mechanics.

## Building & Running

### Requirements
- Android SDK 36 (`platforms/android-36`, `build-tools/36.0.0`)
- JDK 17+ (tested on JDK 23 with Gradle 9.1.0 & AGP 9.0.1)

### Command Line
```powershell
# Run local JVM unit tests
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug

# Build minified, signed release APK (requires keystore.properties — see keystore.properties.example)
.\gradlew.bat assembleRelease
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk` and the release APK at `app/build/outputs/apk/release/app-release.apk`.
You can also open the repository directly in **Android Studio** and run the `app` configuration on an emulator or physical Android device (Android 8.0 / API 26+).
