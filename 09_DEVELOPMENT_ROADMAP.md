# 09 — Development Roadmap

## Phase 0 — Discovery and technical spike

Tasks:
- Confirm min/target SDK and Play requirements.
- Verify WallpaperManager lock/home/both application on reference devices.
- Test `ACTION_USER_PRESENT` receiver lifecycle and restrictions.
- Validate Arabic/Urdu Compose typography and RTL.
- Select Quran/Hadith providers and obtain licenses.
- Confirm prayer calculation provider/library.
- Decide whether backend is required for content credentials and curation.

Exit criteria:
- Architecture decision record approved.
- Device compatibility risks documented.
- Content source and license path approved.

## Phase 1 — Project foundation

Tasks:
- Create Gradle multi-module project.
- Configure Kotlin, Compose, Hilt, Room, DataStore, Coroutines.
- Add navigation and design tokens.
- Add localization resources: `values`, `values-ar`, `values-ur`.
- Add CI build and lint.
- Add crash reporting with privacy-safe settings.

Exit criteria:
- App launches on emulator and physical device.
- Arabic/Urdu RTL smoke tests pass.
- CI builds debug APK.

## Phase 2 — Clock and preview

Tasks:
- Clock domain model and preferences.
- Digital and analog Compose components.
- System-time flow.
- Time/date/timezone/locale handling.
- Clock Studio controls.
- Preview screen and accessibility.

Exit criteria:
- Clock works offline.
- 12/24-hour and numeral choices work.
- Time changes correctly after timezone/time setting change.

## Phase 3 — Wallpaper library and destination handling

Tasks:
- Wallpaper catalog and metadata.
- 100+ licensed image pipeline.
- Thumbnail/full image caching.
- Detail preview/crop.
- Apply lock/home/both.
- Separate destination preferences.
- Error/fallback flows.
- Wallpaper rotation preferences per destination.

Exit criteria:
- Each destination tested independently.
- Applying lock-only does not intentionally alter home selection and vice versa.
- User receives accurate success/failure result.

## Phase 4 — Quran/Hadith content

Tasks:
- Choose approved sources and licensing.
- Create normalized import pipeline.
- Add review states and audit metadata.
- Seed initial verified records.
- Add Arabic/English/Urdu translations.
- Build content library/detail/favourite/report UI.
- Add search and filters.

Exit criteria:
- No unverified entry appears in rotation.
- Every entry has traceable reference and attribution.
- RTL and mixed-direction references pass tests.

## Phase 5 — Content rotation

Tasks:
- Implement rotation policy and history.
- Combined/Quran/Hadith filters.
- Unlock signal adapter.
- Foreground reconciliation.
- Scheduled fallback.
- Deduplication and favourite exclusions.
- Independent wallpaper destination rotation.

Exit criteria:
- Unit tests cover repeat avoidance and missed events.
- Process-death limitation is documented.
- No persistent foreground service is used for unlock detection.

## Phase 6 — Prayer times

Tasks:
- Foreground location flow.
- Manual city fallback.
- Provider adapter.
- Calculation method and Asr school.
- Local schedule cache.
- Manual offsets.
- Next prayer/countdown.
- Date/timezone refresh.
- Offline state.

Exit criteria:
- Permission denied path works.
- Approximate location path works.
- Cached schedule is available offline.
- UI exposes method and location context.

## Phase 7 — AOD and Android compatibility

Tasks:
- AOD preview and capability messaging.
- Lock-screen preview limitations.
- OEM compatibility matrix.
- Keyguard security tests.
- Battery and Doze tests.
- Wallpaper picker fallback.

Exit criteria:
- No claim of universal true AOD.
- No authentication bypass.
- Device-specific fallback tested.

## Phase 8 — Release readiness

Tasks:
- Privacy policy and data safety declarations.
- Third-party license/attribution review.
- Play Store target SDK review.
- Accessibility review.
- Security review.
- Battery profiling.
- Crash/ANR tests.
- Localization QA.
- Backup/restore and Room migrations.
- Store listing and screenshots.

## Definition of done for each task

- Code compiles.
- Unit/instrumentation tests added where appropriate.
- Error and loading states handled.
- No hardcoded secrets.
- UI localized.
- Documentation updated.
- Known limitations stated.
- Reviewer can reproduce the test.
