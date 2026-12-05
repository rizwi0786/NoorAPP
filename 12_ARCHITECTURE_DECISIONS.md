# 12 — Architecture Decision Records

Each record states the decision, why, and any deviation from documents 01–11.

## ADR-001 Module layout: `:app` + `:core:domain`
**Decision.** Two Gradle modules instead of the ~25 proposed in 03 §2.
- `:core:domain`: pure Kotlin (JVM). Models, repository interfaces, the prayer-time calculator, rotation policy and reconciler. No Android dependencies, so it's fast to unit-test.
- `:app`: data (Room, DataStore, seeding), platform adapters (wallpaper, location, receivers), background work, design system and features. Each lives in its own package.

**Why.** 03 §2 itself says "keep modules pragmatic". The stable boundary today is domain vs Android. The package structure mirrors the proposed modules, so splitting them out later is mechanical.

## ADR-002 Prayer times calculated on device (no AlAdhan call in v1)
**Decision.** `PrayerTimeCalculator` implements the standard published solar-position algorithm:
- declination and equation of time
- hour angle for a given sun altitude
- shadow-ratio Asr
- high-latitude rules (middle of night, one-seventh, angle-based)

It ships 12 methods, Standard/Hanafi Asr, and per-prayer minute offsets.

**Why.**
- Offline-first (FR-006, 06 §5 "calculate-on-device").
- No coordinates leave the device (FR-009).
- No provider secrets and no rate limits.

The provider id `noor-local-astronomical-v1` is stored with every cached schedule. An AlAdhan adapter can be added behind `PrayerRepository` later.

**Verification.** A unit test matches the published Umm al-Qura timetable for Makkah on 21 June 2024 to within 2 minutes on all six times. The Node port of the same math matches it exactly.

## ADR-003 Content bundled as a pre-validated asset; no backend in v1
**Decision.** `tools/content-import/` builds `assets/content/noor_content.json`:
- **Quran:** the curated references in `tools/content-import/quran_curated.mjs` (single ayahs that can be understood alone, grouped in 13 topics, no verses of prostration; the file holds references only) joined verbatim to the provided Tanzil Uthmani text (`quran-uthmani`) plus Kanzul Iman Urdu (`ur.kanzuliman`) and English (`en.ahmedraza`).
- **Hadith:** the HadeethEnc records named in `tools/content-import/hadith_curated.json` (ids and a topic only), imported verbatim from the HadeethEnc API with Arabic, English and Urdu joined on the HadeethEnc ID; only records HadeethEnc grades authentic or good are imported.

The exact counts per topic are in `tools/content-import/out/BUILD_REPORT.md`. A record that was in the first list keeps its id (`legacy_ids.json`), so favourites and review decisions stay attached.

Every record carries a SHA-256 of its text. The app re-verifies the hash on import, and a mismatch is never displayed.

**Why.** 06 §5 says the backend is optional when content is bundled under valid licences. No secrets ship in the APK.

## ADR-004 Review gating: debug preview vs release
**Decision.** Every imported record is `PENDING_REVIEW`. A record becomes `VERIFIED` only through `tools/content-import/review_approvals.json`, which a named human reviewer maintains with a date per record.
- Release builds (`ALLOW_UNREVIEWED_CONTENT=false`) display and rotate VERIFIED records only.
- Debug builds also show pending records, always with a visible "Pending review" badge and banner, so reviewers can evaluate the corpus on device.

**Why.** It satisfies 07 §4 ("only VERIFIED entries are eligible for display") without blocking development. Nothing is ever presented as verified when it isn't.

## ADR-005 Wallpapers are original, procedurally drawn artwork
**Decision.** 120 wallpapers (12 Islamic-geometry pattern families × 10 palette pairings) are drawn deterministically on device by `PatternRenderer`, at the device's own resolution.

**Why.** FR-003 requires at least 100 *licensed* images. Original generated artwork has no third-party licensing risk, needs no download or cache pipeline, and stays crisp on any screen. The upper ~40% of each design is kept calm so the system clock stays legible (04 §1). Licence: "NOOR original artwork".

## ADR-006 Reminder on the lock screen = baked into the lock wallpaper
**Decision.** When the user enables it (default on), NOOR draws the active reminder (Arabic, translation and reference) into the *lock* wallpaper it applies, and re-renders it after each rotation.

**Why.** Third-party apps cannot draw on the secure Keyguard or the genuine AOD (08 §3–4). The wallpaper is the only supported surface. Text is never truncated: if it doesn't fit, Arabic is dropped first, then only the reference is shown.

## ADR-007 Unlock rotation
**Decision.**
- `ACTION_USER_PRESENT` is registered at runtime in `Application.onCreate`. It cannot be declared in the manifest for targetSdk ≥ 26.
- There is no foreground service.
- The receiver marks a pending unlock, performs one small Room transaction, and hands wallpaper work to expedited WorkManager.
- On app foreground, `RotationReconciler` rotates **at most once** for any missed unlock or elapsed interval.
- An optional inexact periodic fallback (1h/3h/6h/daily) runs through WorkManager.

The UI labels unlock rotation as best effort everywhere it appears.

## ADR-008 Prayer reminders use inexact window alarms
**Decision.** `AlarmManager.setWindow` with a 2-minute window. No `SCHEDULE_EXACT_ALARM` or `USE_EXACT_ALARM` (08 §6). Notification permission is requested only when the user turns reminders on.

## ADR-009 Location privacy
**Decision.**
- One-shot foreground fix at balanced-power priority; approximate permission is enough.
- Coordinates are rounded to 2 decimals (~1 km) before storage.
- The label comes from the nearest of 162 bundled cities, so there's no network reverse geocoding.
- Manual city or coordinates fallback.
- Settings (which hold the location) are excluded from cloud backup.

## ADR-010 Localization pipeline
**Decision.** UI strings live in a single source (`tools/i18n/strings_*.mjs`) and are generated into `values`, `values-ar` and `values-ur`. The generator fails if any `R.string` key used in code is missing, or if format arguments differ between languages. CI regenerates the files and fails on drift.

Religious text is never part of string resources (04 §4).

**Note.** The Arabic and Urdu UI copy was AI-drafted. That is allowed for UI copy (07 §5), but it must be reviewed by native speakers before release.
