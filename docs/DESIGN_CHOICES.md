# Design Choices & Architecture

This document records the key architectural and product decisions behind **Performance Calendar**, with particular focus on keeping the codebase cleanly portable when expanding to **Desktop (Windows/macOS/Linux)** and **Web** later.

---

## 1. UI Stack: Jetpack Compose + Material 3 (Compose Multiplatform Ready)

### Why Jetpack Compose?
To ensure the Android UI translates as cleanly as possible to Desktop and Web later, the app is built entirely with **Jetpack Compose + Material 3** rather than Android XML Views/Fragments:

- **Direct Desktop & Web Portability**: JetBrains **Compose Multiplatform** compiles the exact same Kotlin `@Composable` UI code to **Android**, **Desktop JVM** (Windows/macOS/Linux via Skiko), and **Web** (Kotlin/Wasm & JS).
- **Zero Android-View Charting Dependencies**: Instead of wrapping Android-only View libraries (such as MPAndroidChart), all interactive line charts, bar charts, moving-average overlays, and sparklines are rendered with pure Compose `Canvas` + `TextMeasurer` in `PerformanceChartCanvas.kt`.
- **Pure Kotlin Multiplatform Dates**: The domain and UI layers use `kotlinx-datetime` (`LocalDate`, `DayOfWeek`, `Month`, `DatePeriod`) instead of `java.time.*`, which is unavailable in Kotlin/Wasm and JS.
- **Strict Platform Boundary**: Every Android-specific API (`Context`, `SQLiteOpenHelper`, `Bitmap`, `FileProvider`, `Intent`) is isolated inside `data/db/`, `data/repository/SqliteCalendarRepository.kt`, `platform/GraphExporter.kt`, and `MainActivity.kt`.

### Future Compose Multiplatform Migration Map
When adding Desktop and Web targets later, the project maps cleanly to KMP source sets:

| Current Package | Future KMP Source Set | Changes Needed |
|---|---|---|
| `domain/model/*` | `commonMain` | None (100% pure Kotlin) |
| `domain/engine/*` | `commonMain` | None (100% pure Kotlin) |
| `domain/repository/*` | `commonMain` | None (interface only) |
| `ui/theme/*`, `ui/components/*`, `ui/screens/*` | `commonMain` | Minimal: swap `LocalContext` export callback into an injected `GraphExportHandler` interface |
| `data/db/*`, `data/repository/SqliteCalendarRepository.kt` | `androidMain` | Add `desktopMain` (SQLite JDBC / SQLDelight) & `wasmJsMain` (IndexedDB / OPFS) implementing `CalendarRepository` |
| `platform/GraphExporter.kt` | `androidMain` | Add `desktopMain` (file save dialog / Skia PNG) & `wasmJsMain` (browser Blob download) |

---

## 2. Visual Aesthetic: Windows 11 Fluent Dark Calendar

The UI takes direct inspiration from the **Windows 11 Dark Theme Calendar**:

| Token | Hex | Role |
|---|---|---|
| `CanvasBg` | `#191919` | Deep dark Mica-style root background |
| `Surface` | `#232323` | Calendar grid container, KPI cards, day inspector |
| `SurfaceElevated` | `#2C2C2C` | Interactive tiles, dialogs, overflow menus |
| `SurfaceMuted` | `#1E1E1E` | Out-of-month calendar padding cells, chart plot wells, text fields |
| `Border` | `#383838` | Crisp 1dp Fluent grid dividers and card borders |
| `Accent` | `#60CDFF` | Windows Fluent sky-blue focus ring, Today badge, active tab underline |
| `TextPrimary` | `#F3F3F3` | High-contrast primary typography |
| `TextSecondary` | `#A6A6A6` | Subtitles, axis labels, muted metadata |

Navigation uses a Compose `HorizontalPager` paired with a Fluent top tab strip so users can **swipe horizontally** or tap tabs across `Calendar`, `Metrics`, `Graphs`, and `Saved`.

---

## 3. Day Rating Scale (1–10) & Colour Interpolation

`RatingColorEngine` defines four perceptual anchor stops along a continuous scale from `1.0` to `10.0`:

- **1.0 — Red**: `#E53935`
- **4.0 — Orange**: `#FB8C00`
- **7.0 — Yellow**: `#FDD835`
- **10.0 — Green**: `#43A047`

For any integer daily rating `r ∈ [1, 10]` or fractional weekly/monthly average `avg ∈ [1.0, 10.0]`:
- `[1.0, 4.0]` linearly interpolates Red → Orange (`t = (avg - 1.0) / 3.0`)
- `(4.0, 7.0]` linearly interpolates Orange → Yellow (`t = (avg - 4.0) / 3.0`)
- `(7.0, 10.0]` linearly interpolates Yellow → Green (`t = (avg - 7.0) / 3.0`)

**Accessibility**: `RgbColor.preferDarkText()` computes relative luminance `(0.2126*R + 0.7152*G + 0.0722*B) / 255`. Bright yellows and light greens automatically switch badge foreground text to dark charcoal (`#141414`) while deeper reds and greens use crisp white (`#F7F7F7`).

### Weekly vs Monthly Averages
- **Week Average**: Computed over all rated days in each 7-day Monday–Sunday calendar row and shown in the dedicated `Wk` column beside every row (and in the Week View banner).
- **Month Average**: Computed strictly over rated days belonging to the displayed calendar month (excluding adjacent-month padding days that appear in the first or last row).

---

## 4. Sparse-Day Metric Charting Across 5 Timeframes

Users often track metrics that only occur on specific weekdays (e.g., *Bench Press* on **Wednesday** and **Friday**). Naive index-based charts distort spacing or break when viewing a Month, 3-Month, 6-Month, or Year window.

Instead, `GraphAnalyticsEngine` computes a true calendar-proportional coordinate for every recorded entry:

```
xFraction = daysBetween(window.startDate, entry.date) / daysBetween(window.startDate, window.endDate)
```

- Every recorded point sits at its exact date position along the X-axis regardless of how many unlogged days sit between entries.
- Line mode connects consecutive recorded entries cleanly across gaps; Bar mode renders crisp bars at each recorded date.
- Supported timeframes: `WEEKLY (1W)`, `MONTHLY (1M)`, `THREE_MONTHS (3M)`, `SIX_MONTHS (6M)`, and `YEARLY (1Y)`.
- An optional **3-point Moving Average** overlays a dashed trend line over recorded entries.

---

## 5. Saved Graphs: Rolling vs Pinned

When the user taps **Save Graph** and assigns a custom name:
- **Rolling (`isRolling = true`)**: Re-anchors automatically to *today* whenever opened, making saved graphs act like live dashboards (e.g., *"Bench Press – Latest 3 Months"*).
- **Pinned (`isRolling = false`)**: Locks to the exact `anchorDate` being inspected when saved (e.g., *"Nov 2026 Cut – Monthly Mood"*), preserving historical snapshots.

Both modes are stored in SQLite, previewed live with a mini sparkline on the **Saved** tab, and exportable as high-resolution dark-theme **PNG** images (`1200×740`) or **CSV** files.

---

## 6. Storage Choice: Direct Relational SQLite over KSP ORMs

Rather than introducing KSP/KAPT annotation-processor plugins (which frequently lag behind bleeding-edge Kotlin/AGP upgrades and tie schemas to Android-only Room annotations), persistence uses Android's built-in **SQLite** via a clean `DatabaseSchema` + `PerformanceDatabaseHelper` + `SqliteCalendarRepository` behind the pure Kotlin `CalendarRepository` interface:

- Full relational SQLite with `PRAGMA foreign_keys = ON`, `ON DELETE CASCADE`, `CHECK` constraints, and date indexes.
- Reactive `MutableStateFlow` updates ensure all four Compose tabs refresh immediately on every write without blocking the main thread.
- Zero compiler-plugin fragility and 1-to-1 SQL schema portability to Desktop SQLite / SQLDelight later.
