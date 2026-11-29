# 01 — Project Vision

## 1. Product summary

NOOR is an Android personalization application that brings Islamic reminders into the user's everyday phone experience through customizable clocks, Islamic wallpapers, Quranic verses, verified Hadith and prayer-time information.

**Product promise:** A beautiful, respectful reminder of faith whenever the user looks at their phone.

## 2. Target users

- Muslims who want Quranic and Hadith reminders throughout the day.
- Users who want Islamic visual personalization.
- Users who want prayer times available at a glance.
- Users who read Arabic, English or Urdu.

Do not assume a user's madhhab, calculation method, translation preference or preferred scholar. Make religious settings explicit and configurable.

## 3. Product pillars

1. **Reliable time:** Clock uses Android system time; no internet dependency.
2. **Trustworthy content:** Every religious item is traceable to a source and reviewed before publication.
3. **Useful prayer information:** Prayer calculations are transparent and adjustable.
4. **Personalization:** Clock, content, wallpaper, language and rotation are configurable.
5. **Respectful Android integration:** Do not claim system lock-screen or AOD control where Android/OEMs do not expose it.
6. **Privacy:** Ask for location only when needed; foreground location first; manual fallback.
7. **Battery efficiency:** No always-running service for cosmetic refreshes.

## 4. Core experience

At a glance, the user sees:
- A chosen wallpaper.
- A customizable clock and date.
- A Quran verse or verified Hadith.
- Prayer information, such as next prayer and time, where the display surface supports it.

The exact visible elements depend on the selected Android surface. The in-app preview must accurately distinguish a preview from content that Android can actually render on the system lock screen.

## 5. Scope for v1

### In scope
- Native Android app using Kotlin and Jetpack Compose.
- Arabic, English and Urdu UI.
- Clock customization and live preview.
- Curated library of at least 100 licensed Islamic wallpapers.
- Independent home and lock wallpaper destination preferences.
- Apply to lock, home, or both.
- Combined Quran/Hadith content library with filters and favourites.
- Content rotation on detected unlock, best effort, plus foreground and schedule fallback.
- Prayer times for Fajr, sunrise, Dhuhr, Asr and Isha.
- Foreground location permission with manual city/coordinates fallback.
- Calculation method and Asr school settings.
- Local caching and offline display of downloaded content and current prayer schedule.
- AOD-inspired low-power preview and device capability explanation.
- Settings, privacy controls and diagnostics.

### Not in scope for v1
- Replacing Android Keyguard or system lock screen.
- Bypassing PIN, password, pattern or biometric authentication.
- Guaranteed arbitrary widgets inside every OEM's genuine AOD.
- Root-only or device-owner-only functionality.
- Social feed, public user-generated religious content, AI-generated Quran/Hadith.
- Continuous precise background location.

## 6. Success measures

- App installs and completes onboarding.
- Wallpaper successfully applied to each selected destination on supported test devices.
- Clock preview matches system time and survives timezone/time changes.
- All published religious entries have verified provenance and translation attribution.
- Prayer schedule shows calculation method and location source.
- Offline mode shows cached content and last-computed prayer schedule.
- No critical crash in onboarding, wallpaper application, prayer setup or content rotation.
- Battery impact remains low; no persistent foreground service for unlock detection.

## 7. Product language

Use “Islamic reminder”, “Quran verse”, “Hadith”, “prayer times” and clear source references. Avoid presenting the app as a religious authority. Include a note that calculated prayer times may differ from a local mosque or authority.
