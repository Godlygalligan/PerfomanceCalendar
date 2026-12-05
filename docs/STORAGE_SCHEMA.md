# Storage & Export Schema

All user data is stored locally on-device in a relational SQLite database named **`performance_calendar.db`** (currently schema version `1`) with foreign-key enforcement enabled (`PRAGMA foreign_keys = ON`).

---

## 1. SQLite Tables

### `day_entries`
Stores daily 1–10 ratings and free-text notes. One row per calendar date.

| Column | SQL Type | Constraints / Format |
|---|---|---|
| `date` | `TEXT` | `PRIMARY KEY NOT NULL` — ISO-8601 `yyyy-MM-dd` (e.g. `2026-12-05`) |
| `rating` | `INTEGER` | Nullable; `CHECK (rating IS NULL OR (rating >= 1 AND rating <= 10))` |
| `note` | `TEXT` | `NOT NULL DEFAULT ''` |
| `updated_at` | `INTEGER` | `NOT NULL` — Epoch milliseconds |

> If a user clears both the rating and note for a date, the row is removed to keep the table compact.

---

### `metric_definitions`
Stores user-configured custom metrics (such as *Bench Press*, *Running Distance*, *Sleep*).

| Column | SQL Type | Constraints / Format |
|---|---|---|
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` |
| `name` | `TEXT` | `NOT NULL` |
| `unit` | `TEXT` | `NOT NULL DEFAULT ''` (e.g. `kg`, `km`, `hrs`, `mins`) |
| `color_hex` | `INTEGER` | `NOT NULL` — 64-bit ARGB long (e.g. `0xFF60CDFF`) |
| `scheduled_days_mask` | `INTEGER` | `NOT NULL DEFAULT 0` — 7-bit weekday bitmask (see below) |
| `created_at` | `INTEGER` | `NOT NULL` — Epoch milliseconds |
| `archived` | `INTEGER` | `NOT NULL DEFAULT 0` (`0` = active, `1` = archived) |

#### Weekday Bitmask (`scheduled_days_mask`)
Each ISO day of week maps to bit `(isoDayNumber - 1)`:

| Day | Bit | Value |
|---|---|---|
| Monday | `1 << 0` | `1` |
| Tuesday | `1 << 1` | `2` |
| Wednesday | `1 << 2` | `4` |
| Thursday | `1 << 3` | `8` |
| Friday | `1 << 4` | `16` |
| Saturday | `1 << 5` | `32` |
| Sunday | `1 << 6` | `64` |

Example: **Wednesday & Friday** = `4 | 16` = `20`.

---

### `metric_logs`
Stores individual numeric recordings for a metric on a given date.

| Column | SQL Type | Constraints / Format |
|---|---|---|
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` |
| `metric_id` | `INTEGER` | `NOT NULL`, `FOREIGN KEY REFERENCES metric_definitions(id) ON DELETE CASCADE` |
| `date` | `TEXT` | `NOT NULL` — ISO-8601 `yyyy-MM-dd` |
| `value` | `REAL` | `NOT NULL` — Double-precision numeric measurement |
| `note` | `TEXT` | `NOT NULL DEFAULT ''` |
| `updated_at` | `INTEGER` | `NOT NULL` — Epoch milliseconds |

- **Unique Constraint**: `UNIQUE(metric_id, date)` — upserting a value for the same metric & date cleanly replaces the previous recording.
- **Indexes**:
  - `idx_metric_logs_metric_date (metric_id, date)` — accelerates timeframe graph queries.
  - `idx_metric_logs_date (date)` — accelerates daily inspector lookups.

---

### `saved_graphs`
Stores user-named graph presets so they can be reopened live or exported at any time.

| Column | SQL Type | Constraints / Format |
|---|---|---|
| `id` | `INTEGER` | `PRIMARY KEY AUTOINCREMENT` |
| `name` | `TEXT` | `NOT NULL` — User-chosen graph title |
| `source_type` | `TEXT` | `NOT NULL` — `DAY_RATING` or `CUSTOM_METRIC` |
| `metric_id` | `INTEGER` | Nullable; `FOREIGN KEY REFERENCES metric_definitions(id) ON DELETE CASCADE` |
| `timeframe` | `TEXT` | `NOT NULL` — `WEEKLY`, `MONTHLY`, `THREE_MONTHS`, `SIX_MONTHS`, `YEARLY` |
| `chart_style` | `TEXT` | `NOT NULL` — `LINE` or `BAR` |
| `show_moving_average` | `INTEGER` | `NOT NULL DEFAULT 0` (`0` = off, `1` = on) |
| `is_rolling` | `INTEGER` | `NOT NULL DEFAULT 1` (`1` = Live rolling window ending today, `0` = Pinned to `anchor_date`) |
| `anchor_date` | `TEXT` | `NOT NULL` — ISO-8601 `yyyy-MM-dd` anchor used when `is_rolling = 0` |
| `created_at` | `INTEGER` | `NOT NULL` — Epoch milliseconds |

---

## 2. File Exports (PNG & CSV)

Exported files are written to the app's private cache folder `<cacheDir>/exports/` and shared safely via Android `FileProvider` (`com.performancecalendar.fileprovider`, configured in `app/src/main/res/xml/file_paths.xml`):

- **Graph PNG (`image/png`)**: `1200×740` dark-themed card rendered by `GraphExporter.renderSeriesBitmap()`, including title, timeframe, average summary, gridlines, plotted data, and optional moving average trend line.
- **Graph CSV (`text/csv`)**: Includes metadata comment lines (`# Graph`, `# Timeframe`, `# Entries`) followed by `date,value,unit` rows.
- **Full Backup CSV (`text/csv`)**: Exported from the top-right overflow menu (`⋮` → *Export All Data (CSV)*) with columns `date,day_rating,day_note,metric_name,metric_value,metric_unit`.
- **CSV Import (`⋮` → *Import Data (CSV)*)**: Accepts both full backup CSVs and single-graph CSVs via Android's document picker (`OpenDocument`). Before writing, `CsvImporter.analyzeConflicts()` compares incoming rows against existing SQLite data; if any ratings, notes, or metric values differ on overlapping dates, the user is prompted to either **Prioritize Current Data (Keep existing)** or **Prioritize New CSV Data (Overwrite existing)** before applying the merge atomically in a single SQLite transaction.
