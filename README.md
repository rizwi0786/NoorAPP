# NOOR — Islamic reminders, clock, wallpapers & prayer times (Android)

A native Android app (Kotlin, Jetpack Compose, Material 3) built from the specifications in `01_…` through `10_…`. Architecture decisions and deviations are in [`12_ARCHITECTURE_DECISIONS.md`](12_ARCHITECTURE_DECISIONS.md). Current state and known limitations are in [`DEVELOPMENT_STATUS.md`](DEVELOPMENT_STATUS.md).

## Repository layout

```
WP_app/
├─ 01…12 *.md                     Product, design and policy documents
├─ quran_arabic.json, urdu_quran.json, english_quran.json
│                                 Full Quran editions the content pipeline copies text from
├─ NOOR_QURAN_750.json, NOOR_HADITH_250.json
│                                 The first reference lists (superseded; their ids live on in legacy_ids.json)
├─ tools/
│  ├─ content-import/             Curated lists (quran_curated.mjs, hadith_curated.json) → verbatim
│  │                              import → bundled content asset (+ review approvals)
│  └─ i18n/                       Single-source EN/AR/UR UI strings → res/values*/strings.xml
├─ noor-android/                  Gradle project
│  ├─ core/domain/                Pure Kotlin: models, prayer calculator, rotation policy (+ tests)
│  └─ app/                        Data, platform adapters, background work, Compose UI
└─ .github/workflows/android.yml  CI: string check, unit tests, lint, debug APK
```

## Build

Requirements: **JDK 17** and the **Android SDK** (platform 35, build-tools 35). Android Studio Ladybug or newer bundles both.

```bash
cd noor-android
./gradlew :core:domain:test          # prayer math, rotation, numerals
./gradlew :app:testDebugUnitTest     # bundled content integrity
./gradlew :app:assembleDebug         # → app/build/outputs/apk/debug/
./gradlew :app:connectedDebugAndroidTest   # Room DAO tests (device/emulator)
```

If the SDK isn't on `ANDROID_HOME`, create `noor-android/local.properties` with `sdk.dir=/path/to/Android/sdk`.

## Content pipeline

```bash
node tools/content-import/import_hadith.mjs   # HadeethEnc → out/hadith_imported.json (cached, rate-limited)
node tools/content-import/build_content.mjs   # joins + hashes → app/src/main/assets/content/noor_content.json
```

- All text is copied **verbatim** from the cited sources. Nothing is generated, paraphrased or "fixed".
- Every record starts as `PENDING_REVIEW`.
- **To publish a record:** a qualified reviewer completes the checklist in `07_ISLAMIC_CONTENT_POLICY.md` §4, adds the record id, their name and the date to `tools/content-import/review_approvals.json`, then re-runs `build_content.mjs`.
- **Release builds show only `VERIFIED` records.** Debug builds also show pending records, with a "Pending review" badge.

## UI strings

Edit `tools/i18n/strings_a.mjs` / `strings_b.mjs` (each key is `[English, Arabic, Urdu]`), then run:

```bash
node tools/i18n/generate_strings.mjs
```

Don't edit the generated `strings.xml` files by hand.
