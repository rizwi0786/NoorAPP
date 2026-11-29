# 05 — Database Design

Use Room. The SQL below is a conceptual reference; implement equivalent Room entities, indexes, foreign keys and migrations. Store timestamps in UTC epoch milliseconds and dates as ISO-8601 local dates where applicable.

## 1. Entity catalogue

### `wallpaper`
- `id` TEXT PRIMARY KEY
- `title` TEXT NOT NULL
- `category_id` TEXT
- `asset_uri` TEXT NOT NULL
- `thumbnail_uri` TEXT
- `local_path` TEXT
- `width` INTEGER
- `height` INTEGER
- `is_amoled` INTEGER NOT NULL DEFAULT 0
- `license_name` TEXT NOT NULL
- `license_url` TEXT
- `attribution` TEXT
- `review_status` TEXT NOT NULL
- `created_at` INTEGER NOT NULL

### `wallpaper_destination_preference`
One row per destination (`LOCK`, `HOME`).
- `destination` TEXT PRIMARY KEY
- `selected_wallpaper_id` TEXT
- `rotation_enabled` INTEGER NOT NULL
- `rotation_mode` TEXT NOT NULL
- `last_applied_at` INTEGER
- `last_rotated_at` INTEGER

### `religious_content`
Unified content catalogue:
- `id` TEXT PRIMARY KEY
- `content_type` TEXT NOT NULL CHECK Quran/HADITH
- `category_id` TEXT
- `source_id` TEXT NOT NULL
- `reference_key` TEXT NOT NULL
- `arabic_text` TEXT
- `display_language` TEXT NOT NULL
- `translation_text` TEXT
- `translator_or_edition` TEXT
- `hadith_grade` TEXT
- `grading_authority` TEXT
- `review_status` TEXT NOT NULL
- `reviewed_by` TEXT
- `reviewed_at` INTEGER
- `license_name` TEXT
- `license_url` TEXT
- `content_hash` TEXT NOT NULL
- `is_active` INTEGER NOT NULL DEFAULT 0

### `content_translation`
- `id` TEXT PRIMARY KEY
- `content_id` TEXT NOT NULL
- `language_code` TEXT NOT NULL (`ar`, `en`, `ur`)
- `text` TEXT NOT NULL
- `translator_or_edition` TEXT
- `license_name` TEXT
- `license_url` TEXT
- FK content_id -> religious_content.id
- UNIQUE(content_id, language_code, translator_or_edition)

### `content_favourite`
- `content_id` TEXT PRIMARY KEY
- `created_at` INTEGER NOT NULL

### `content_history`
- `id` INTEGER PRIMARY KEY AUTOINCREMENT
- `content_id` TEXT NOT NULL
- `trigger_type` TEXT NOT NULL
- `shown_at` INTEGER NOT NULL
- `destination_surface` TEXT
- Index on `(shown_at)` and `(content_id, shown_at)`.

### `wallpaper_history`
- `id` INTEGER PRIMARY KEY AUTOINCREMENT
- `wallpaper_id` TEXT NOT NULL
- `destination` TEXT NOT NULL
- `applied_at` INTEGER NOT NULL
- Index on `(destination, applied_at)`.

### `prayer_schedule`
- `id` TEXT PRIMARY KEY
- `local_date` TEXT NOT NULL
- `latitude_rounded` REAL
- `longitude_rounded` REAL
- `location_label` TEXT
- `timezone_id` TEXT NOT NULL
- `provider` TEXT NOT NULL
- `calculation_method` TEXT NOT NULL
- `asr_school` TEXT NOT NULL
- `fajr` TEXT NOT NULL
- `sunrise` TEXT NOT NULL
- `dhuhr` TEXT NOT NULL
- `asr` TEXT NOT NULL
- `maghrib` TEXT NOT NULL
- `isha` TEXT NOT NULL
- `fetched_at` INTEGER NOT NULL
- `is_manual_override` INTEGER NOT NULL DEFAULT 0
- UNIQUE(local_date, timezone_id, provider, calculation_method, asr_school)

### `prayer_adjustment`
- `prayer_name` TEXT PRIMARY KEY
- `offset_minutes` INTEGER NOT NULL DEFAULT 0

### `user_preferences`
Use DataStore for simple settings; Room only for relational or history data. Preferences include:
- app_language
- content_filter
- quote_rotation_trigger
- quote_rotation_interval
- avoid_recent_count
- selected_translation_id
- calculation_method
- asr_school
- location_mode
- clock_style
- clock_24_hour
- clock_numerals
- clock_font
- clock_size
- clock_color
- show_date
- show_hijri_date

## 2. SQL reference

```sql
CREATE TABLE wallpaper (
  id TEXT PRIMARY KEY NOT NULL,
  title TEXT NOT NULL,
  category_id TEXT,
  asset_uri TEXT NOT NULL,
  thumbnail_uri TEXT,
  local_path TEXT,
  width INTEGER,
  height INTEGER,
  is_amoled INTEGER NOT NULL DEFAULT 0,
  license_name TEXT NOT NULL,
  license_url TEXT,
  attribution TEXT,
  review_status TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE wallpaper_destination_preference (
  destination TEXT PRIMARY KEY NOT NULL,
  selected_wallpaper_id TEXT,
  rotation_enabled INTEGER NOT NULL DEFAULT 0,
  rotation_mode TEXT NOT NULL DEFAULT 'MANUAL',
  last_applied_at INTEGER,
  last_rotated_at INTEGER
);

CREATE TABLE religious_content (
  id TEXT PRIMARY KEY NOT NULL,
  content_type TEXT NOT NULL,
  category_id TEXT,
  source_id TEXT NOT NULL,
  reference_key TEXT NOT NULL,
  arabic_text TEXT,
  review_status TEXT NOT NULL,
  reviewed_by TEXT,
  reviewed_at INTEGER,
  content_hash TEXT NOT NULL,
  is_active INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE content_translation (
  id TEXT PRIMARY KEY NOT NULL,
  content_id TEXT NOT NULL,
  language_code TEXT NOT NULL,
  text TEXT NOT NULL,
  translator_or_edition TEXT,
  license_name TEXT,
  license_url TEXT,
  FOREIGN KEY(content_id) REFERENCES religious_content(id),
  UNIQUE(content_id, language_code, translator_or_edition)
);

CREATE TABLE content_history (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  content_id TEXT NOT NULL,
  trigger_type TEXT NOT NULL,
  shown_at INTEGER NOT NULL,
  destination_surface TEXT
);

CREATE INDEX idx_content_history_shown_at
ON content_history(shown_at);

CREATE INDEX idx_content_history_content_shown
ON content_history(content_id, shown_at);

CREATE TABLE prayer_schedule (
  id TEXT PRIMARY KEY NOT NULL,
  local_date TEXT NOT NULL,
  timezone_id TEXT NOT NULL,
  provider TEXT NOT NULL,
  calculation_method TEXT NOT NULL,
  asr_school TEXT NOT NULL,
  fajr TEXT NOT NULL,
  sunrise TEXT NOT NULL,
  dhuhr TEXT NOT NULL,
  asr TEXT NOT NULL,
  maghrib TEXT NOT NULL,
  isha TEXT NOT NULL,
  fetched_at INTEGER NOT NULL,
  is_manual_override INTEGER NOT NULL DEFAULT 0
);
```

## 3. Data rules

- Use stable source IDs and reference keys; never identify a verse by translated text.
- Preserve original Arabic text exactly as supplied by an approved source.
- Translation rows are separate and carry translator/license attribution.
- Only `review_status = VERIFIED` and `is_active = true` content may enter rotation.
- Use Room transactions when changing active content and history.
- Use migrations; never destructive migration in production.
- Cache downloaded wallpapers with bounded storage and a user-visible clear-cache option.
- Avoid storing exact coordinates permanently unless the user opts in; round or store city/provider context where possible.
