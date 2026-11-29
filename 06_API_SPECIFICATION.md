# 06 — API Specification and Integrations

## 1. Integration strategy

NOOR can be offline-first without requiring a user account. External services are used for initial/scheduled content synchronization and prayer-time calculation. Keep all third-party credentials on a backend.

### External integrations

1. Quran Foundation Content APIs for Quran text and approved translations.
2. Hadith source/provider adapter. Confirm available endpoint, authenticity metadata, licensing and redistribution rights before selecting provider.
3. AlAdhan prayer-times API as an initial provider adapter; allow local calculation library or another provider later.
4. Android Fused Location Provider for one-shot foreground location.
5. Optional Firebase services for crash reporting and content delivery; do not make Firebase mandatory for core offline use.

## 2. Quran Foundation

Documentation: https://api-docs.quran.foundation/docs/api-reference/

Current official quickstart describes Content APIs, server-side credentials and granular read scopes. The mobile app must call NOOR backend or consume a licensed, pre-packaged dataset. Never embed a Quran Foundation `client_secret` in the APK.

Backend integration outline:
- Backend obtains OAuth2 client-credentials token.
- Backend caches token until near expiry.
- Backend calls Quran Foundation Content API with required headers.
- Backend maps response into NOOR's normalized content schema.
- Backend validates license/attribution and content provenance before publishing.
- Pre-live data is for development and has limited dataset; production access is subject to approval.

Do not hardcode endpoint details beyond the currently approved API reference. Implement a provider adapter and pin API version in configuration.

## 3. Hadith provider

Treat Hadith as a separate provider adapter. The provider must supply or allow verification of:
- Collection
- Hadith reference/number
- Arabic original (where available)
- Translation and translator
- Grade and grading authority
- Edition/version
- Redistribution and commercial-use terms

Do not scrape websites or bundle text without rights. If using Quran Foundation's Hadith content scope, confirm the approved endpoint, data coverage, grades and licensing in the developer console/API reference. Do not assume every Hadith collection or grading is available.

## 4. AlAdhan prayer API

Base URL: `https://api.aladhan.com/v1`

Daily coordinate-based endpoint documented as:
`GET /timings/{date}?latitude={lat}&longitude={lon}&method={method}&school={school}`

Date format in provider docs: `DD-MM-YYYY`.

Common parameters (confirm current API schema before coding):
- `latitude`
- `longitude`
- `method` calculation method ID
- `school` Asr juristic method
- `tune` optional per-prayer minute adjustments
- `timezonestring` where supported

Response mapper must normalize:
- Fajr
- Sunrise
- Dhuhr
- Asr
- Maghrib
- Isha
- timezone
- method metadata

Do not expose provider response models to the UI/domain. Map to `PrayerDaySchedule`.

Provider timings may differ from local mosque/government authority. UI must show selected method and support user adjustments.

## 5. Optional NOOR backend

Backend is optional for v1 if content is bundled under valid licenses and prayer calculations are local/provider direct without secrets. Recommended production architecture:
- Android app never holds third-party server secrets.
- Backend exposes normalized content catalog and sync manifests.
- Backend performs content validation and publishing workflow.
- Backend may proxy prayer API if needed, but do not send exact coordinates unless necessary and disclosed.
- No account required for basic experience.

Starter endpoint contract is in `11_OPENAPI_NOOR_BACKEND.yaml`.

## 6. API reliability

- HTTPS only.
- Connection/read timeouts.
- Bounded retries with exponential backoff and jitter.
- Respect `429` and `Retry-After`.
- Cache with ETag/Last-Modified where supported.
- Validate schema and content hash.
- Do not retry non-retryable 4xx responses blindly.
- Never log access tokens, secrets, precise coordinates or full religious content payloads unnecessarily.
