# NOOR — Development Status

**Date:** 2026-11-29 · **Version:** 0.1.0

## Build status (actual results)
Built locally with JDK 17.0.21 (Temurin), Android SDK platform 35 / build-tools 35.0.0 and Gradle 8.11.1. The toolchain is in `D:\noorapp\.toolchain`.

| Command | Result |
|---|---|
| `:core:domain:test` | ✅ 31/31 passed (Prayer 8, Rotation policy 10, Reconciler 7, Numerals 6) |
| `:app:testDebugUnitTest` | ✅ 9/9 passed (content asset integrity) |
| `:app:lintDebug` | ✅ 0 errors, 82 warnings (72 are "newer dependency available") |
| `:app:assembleDebug` | ✅ `app-debug.apk` (22.6 MB, unminified) |
| `:app:assembleRelease` | ✅ `app-release-unsigned.apk` (4.5 MB, R8-minified, **unsigned**) |
| `:app:assembleDebugAndroidTest` | ✅ compiles; **not run** (needs a device or emulator) |

The first build surfaced 3 compile errors and 3 lint errors, all fixed. The app has **not yet been launched on a device**, so UI and runtime behaviour are unverified.

To build from a terminal on this machine:

```bash
export JAVA_HOME=D:/noorapp/.toolchain/jdk GRADLE_USER_HOME=D:/noorapp/.toolchain/gradle-home
cd noor-android && ./gradlew :core:domain:test :app:testDebugUnitTest :app:assembleDebug
```

If a build fails with "Could not move temporary workspace", re-run it. That error is Windows antivirus locking freshly downloaded files. Adding `D:\noorapp\.toolchain` to the Defender exclusions prevents it.

Also verified: the prayer calculator matches the published Umm al-Qura timetable for Makkah (21 June 2024) to the minute, and every content hash matches its text.

## Implemented (by roadmap phase)
| Phase | Status |
|---|---|
| 1 Foundation | Gradle (`:app`, `:core:domain`), Hilt, Room (exported schema), DataStore, WorkManager, navigation, Material 3 theme, EN/AR/UR + RTL, CI workflow |
| 2 Clock & preview | Digital, stacked and analog styles; 12/24-hour; numerals; font, size, weight, colour, alignment, position; date, weekday, Hijri and seconds; system time only; lock-screen preview with safe-area guides and language test |
| 3 Wallpapers | 120 original generated designs; categories and favourites; detail with licence info; apply to Lock/Home/Both with confirmation; independent per-destination preferences and rotation; warning when lock mirrors home; system-picker fallback; never reports success without platform confirmation |
| 4 Content | Verbatim import pipeline (Tanzil + Kanzul Iman, HadeethEnc); review states and approval manifest; library with Combined/Quran/Hadith tabs, search, topics, favourites, hide; detail with full attribution, grade, explanation and content hash; report issue (stored locally); share with reference |
| 5 Rotation | Pure, tested policy (avoid recent, filters, exclusions, favourites-only); best-effort unlock receiver; at-most-once foreground reconcile; inexact interval fallback; reminder baked into the lock wallpaper |
| 6 Prayer | On-device calculation with 12 methods, Asr school and high-latitude rules; foreground one-shot location, rounded; 162-city offline picker and manual coordinates; per-prayer offsets; next-prayer countdown; 30-day cache; refresh on time, timezone, locale or boot; opt-in inexact reminders and a test notification |
| 7 AOD & compatibility | AOD-style preview with AMOLED, minimal and element toggles; honest capability messaging; diagnostics screen (wallpaper flags, AOD setting, unlock receiver, content counts, OEM battery note) |
| 8 Release readiness | **Not started** (see below) |

## Tests
- `core/domain`: `PrayerTimeCalculatorTest` (8), `ContentRotationPolicyTest` (10), `RotationReconcilerTest` (7), `NumeralsTest` (6).
- `app` unit: `ContentAssetIntegrityTest` (11).
- `app` instrumented: `ContentDaoTest` (4, in-memory Room).

## Release blockers
1. **Scholarly review.** Every record is `PENDING_REVIEW` (counts: `tools/content-import/out/BUILD_REPORT.md`), so **a release build currently shows no reminders.** A qualified reviewer must add approvals to `tools/content-import/review_approvals.json` (07 §4) and re-run `build_content.mjs`.
2. **Licensing.** Confirm redistribution terms for `ur.kanzuliman` and `en.ahmedraza`, and confirm that `en.ahmedraza` is the intended "Treasure of Faith" edition. Record the HadeethEnc translation version numbers. Get legal review (07 §6).
3. **UI copy review.** Native speakers need to review the Arabic and Urdu interface text, which was AI-drafted.
4. **Device matrix (08 §8).** Test lock/home/both behaviour, unlock delivery, notifications and battery on Pixel, Samsung, OnePlus, Xiaomi and Motorola, with a secure lock enabled.
5. **Store work.** Privacy policy and data-safety form, target SDK check against current Play requirements, store listing and screenshots, battery profiling, accessibility audit.

## Known limitations
- Unlock rotation only works while NOOR's process is alive. This is by design (no foreground service) and is disclosed in the UI.
- Prayer reminders may arrive up to 2 minutes late (inexact alarms).
- The Hijri date uses the JDK's Umm al-Qura calendar, so it can differ from local sighting by a day. This is labelled in the UI.
- Reports are stored only on the device; there is no backend to send them to yet.
- There is no home-screen widget.
- There is no AlAdhan provider adapter; the calculation runs on device (ADR-002).

## Recommended next milestone
Install the debug APK on a phone (`adb install app/build/outputs/apk/debug/app-debug.apk`) and run `:app:connectedDebugAndroidTest`. Then do a first device pass on a Pixel and a Samsung covering wallpaper destinations and the unlock flow.
