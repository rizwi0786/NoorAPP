# 02 — Product Requirements Document (PRD)

## 1. Product configuration

| Decision | Baseline |
|---|---|
| App name | NOOR |
| Platform | Android |
| Language support | Arabic, English, Urdu |
| Prayer location | Foreground device location; manual fallback |
| Quote default | Combined Quran + verified Hadith |
| Quote rotation | On detected unlock; best effort |
| Wallpaper destination | Lock, home, or both |
| Wallpaper preferences | Independent per destination |
| Offline | Cached content and prayer schedule |
| AOD | AOD-inspired only unless OEM capability exists |

## 2. Personas and user stories

### Personalization user
- As a user, I can preview clock styles before applying one.
- I can select a wallpaper and choose lock screen, home screen or both.
- I can use different wallpapers for home and lock screens.
- I can independently enable or disable rotation for each destination.

### Islamic content user
- I can see Arabic and a translation.
- I can choose Arabic, English or Urdu as the display language.
- I can inspect the exact Quran or Hadith reference.
- I can filter Quran-only, Hadith-only or combined content.
- I can favourite an item and prevent it from appearing again.
- I can report a content issue.

### Prayer-time user
- I can grant foreground location permission to calculate prayer times.
- If I decline location, I can select a city manually.
- I can select calculation method and Asr school.
- I can adjust timings manually.
- I can see the next prayer and countdown.
- I can use the last cached schedule offline.

## 3. Functional requirements

### FR-001 Onboarding
- Explain the product and Android limitations.
- Request permissions contextually, not all at once.
- Explain why location is needed before invoking the Android permission prompt.
- Allow onboarding to continue without location by using manual city selection.
- Do not request notification permission until the user enables reminders.

### FR-002 Clock
- Render digital and analog styles.
- Support 12/24-hour format, locale-aware numerals, date, weekday and optional Hijri date.
- Provide font, size, weight, colour, alignment and position controls.
- Support safe-area and cutout-aware preview.
- Update from system time; respond to time, timezone and locale changes.
- Do not use a remote time API.

### FR-003 Wallpapers
- Catalog at least 100 licensed images with categories, aspect ratio, attribution and local/remote asset metadata.
- Support preview, favourites, download/cache and apply.
- Destination choices: LOCK, HOME, BOTH.
- Store home and lock selected wallpaper IDs independently.
- Support manual and automatic rotation independently for home and lock.
- Never change a destination that the user did not select.
- If OEM/system UI cannot apply a chosen destination, explain and offer system wallpaper picker fallback.
- Preserve user choice; never silently overwrite a wallpaper during onboarding.

### FR-004 Religious content
- Support Quran and Hadith content types.
- Default filter is combined.
- Every record must include source, reference, language, translation/translator and review state.
- Never publish unreviewed entries as verified.
- Display Arabic text accurately with RTL layout and Arabic shaping.
- Display translation and source reference.
- Allow user to open full details.
- Allow favourites, hide, report issue and category filters.
- Rotation must avoid immediate repetition and respect user preferences.
- No generative AI may create or alter source religious text.

### FR-005 Rotation
- Default trigger: each detected unlock.
- Trigger must be best effort because Android process lifecycle and OEM restrictions prevent universal guaranteed delivery.
- On eligible `ACTION_USER_PRESENT` delivery, update the selected reminder and eligible wallpaper destinations.
- Also reconcile on app foreground/resume.
- If an unlock event was missed while process was dead, do not replay multiple rotations; perform at most one reconciliation according to the saved state.
- Optional fallback intervals: 1 hour, 3 hours, 6 hours, daily, or off.
- Do not promise exact scheduled execution from WorkManager.
- Keep clock updates separate from content rotation.

### FR-006 Prayer times
- Display Fajr, Sunrise, Dhuhr, Asr, Maghrib and Isha.
- Use selected provider/calculation method and store its identifier.
- Support Asr juristic method (Hanafi / Shafi'i, as exposed by provider/library).
- Store timezone, coordinates or selected city, date and calculation settings used.
- Support manual minute offsets per prayer.
- Refresh after local date, timezone, location or calculation settings change.
- Cache daily/monthly results.
- Show “calculated” and selected method; do not imply mosque authority.
- Manual mosque adjustments override calculated values when configured.

### FR-007 AOD and lock-screen integration
- Provide an AOD-style preview.
- Explain that third-party apps cannot universally replace Android Keyguard or render arbitrary UI inside OEM AOD.
- Do not use accessibility services to simulate lock-screen control.
- Do not collect or interact with credentials.
- Never use `showWhenLocked` to impersonate secure Keyguard.
- A custom Activity is a companion surface only and must not be represented as the system lock screen.

### FR-008 Localization
- Localize all app UI in Arabic, English and Urdu.
- Arabic and Urdu screens support RTL.
- Religious Arabic source text must not be machine-translated or altered.
- Store content language and translation language separately.
- Use locale-aware dates and numerals, with user override.

### FR-009 Privacy
- Foreground location only by default.
- Approximate location must remain usable; explain that prayer-time accuracy can vary.
- Do not require background location.
- Do not upload coordinates unless a remote API call is necessary and disclosed.
- Prefer calculate-on-device or send coarse location/city where adequate.
- Provide location reset and data deletion.

## 4. Non-functional requirements

- Min SDK: propose API 26 initially; architect for newer Android APIs and confirm final Play requirements before release.
- Target SDK: latest stable required by Google Play at release time.
- App startup: avoid blocking main thread on database/network/image work.
- Offline: cached quotes, wallpapers and current prayer schedule remain available.
- Accessibility: TalkBack labels, scalable text, contrast, reduced motion.
- Battery: no permanent foreground service for clock or unlock detection.
- Security: secrets never embedded in APK; use HTTPS; validate remote data.
- Reliability: database migrations and retry-safe sync.
- Observability: crash reporting with privacy-safe logs; never log precise coordinates or religious preference unnecessarily.

## 5. Acceptance criteria

A release candidate is acceptable only when:
1. User can choose lock, home or both wallpaper destinations.
2. Home and lock selections persist independently.
3. Applying to both uses supported Android APIs or a clearly explained system picker fallback.
4. Clock follows system time offline.
5. Arabic/English/Urdu UI renders correctly, including RTL.
6. Quran/Hadith content displays source references.
7. No unreviewed religious entry is presented as verified.
8. Prayer settings and calculation method are visible.
9. Location denial does not block app use.
10. Unlock rotation is labelled best effort and has a fallback.
11. AOD limitations are disclosed.
12. PIN/biometric authentication remains entirely under Android control.
