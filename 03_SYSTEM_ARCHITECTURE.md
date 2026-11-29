# 03 — System Architecture

## 1. Architectural style

Use modular Clean Architecture with MVVM:
- Presentation: Compose screens, ViewModels, UI state.
- Domain: entities, repository interfaces, use cases and business rules.
- Data: Room, DataStore, network clients, mappers and repository implementations.
- Platform: Android system integrations (wallpaper, location, broadcasts, alarms).
- Background: WorkManager workers and carefully scoped receivers.

Use Kotlin Coroutines and Flow. UI must not access DAOs or Retrofit services directly.

## 2. Proposed modules

```text
:app
:core:common
:core:designsystem
:core:database
:core:network
:core:datastore
:core:localization
:core:permissions
:domain
:data
:feature:onboarding
:feature:dashboard
:feature:clock
:feature:wallpapers
:feature:content
:feature:prayer
:feature:settings
:feature:preview
:platform:wallpaper
:platform:location
:platform:unlock
:platform:time
:platform:aod
:background
```

Keep modules pragmatic. Do not split every class into a Gradle module; modules represent stable boundaries.

## 3. Key domain models

- `ClockPreferences`
- `Wallpaper`
- `WallpaperDestination` = LOCK | HOME | BOTH
- `WallpaperRotationPreferences` (separate lock/home settings)
- `ReligiousContent`
- `QuranEntry`
- `HadithEntry`
- `ContentSelectionPreferences`
- `ContentRotationState`
- `PrayerCalculationPreferences`
- `PrayerDaySchedule`
- `LocationSnapshot`
- `AodCapability`
- `DeviceCompatibility`

## 4. Key interfaces

```kotlin
interface WallpaperRepository {
    suspend fun getCatalog(filter: WallpaperFilter): List<Wallpaper>
    suspend fun applyWallpaper(id: String, destination: WallpaperDestination): WallpaperApplyResult
    suspend fun getPreferences(): WallpaperPreferences
    suspend fun updatePreferences(preferences: WallpaperPreferences)
}

interface ContentRepository {
    fun observeNextContent(): Flow<ReligiousContent?>
    suspend fun rotateContent(trigger: RotationTrigger): ReligiousContent?
    suspend fun setFavourite(contentId: String, favourite: Boolean)
    suspend fun reportContentIssue(contentId: String, reason: String)
}

interface PrayerRepository {
    suspend fun getSchedule(date: LocalDate): PrayerDaySchedule
    suspend fun refreshSchedule(reason: PrayerRefreshReason)
}

interface ClockRepository {
    fun observeClockPreferences(): Flow<ClockPreferences>
}
```

Platform APIs must be wrapped behind interfaces so they can be tested and mocked.

## 5. Data flow

### Wallpaper application
Compose selection -> ViewModel -> ApplyWallpaperUseCase -> WallpaperRepository -> WallpaperPlatformDataSource -> WallpaperManager / system picker fallback -> result -> UI confirmation.

### Content rotation
Unlock signal (if delivered) -> UnlockEventHandler -> RotateContentUseCase -> Room transaction -> update active content state -> refresh eligible wallpaper only if rotation preference says so. Never rotate clock data.

### Prayer refresh
Foreground location permission -> Fused Location Provider one-shot fix -> PrayerCalculationProvider -> normalize timezone/date -> cache Room schedule -> UI observes Room. If no location, ask user to choose city manually.

### Content sync
App/backend sync -> validate schema and provenance -> store locally -> UI reads Room. Backend credentials must not be in Android app.

## 6. Background execution policy

- Clock: update while visible using lifecycle-aware time flow; no background worker.
- Unlock: register a receiver using the correct Android version-aware rules; delivery is best effort. Do not keep process alive.
- Content rotation: execute a small local transaction on unlock event; if no event, reconcile when app next becomes active.
- Scheduled sync: WorkManager, network constraints, exponential backoff.
- Prayer reminders: notifications with appropriate user consent and alarm policy; exact alarms only if product/legal policy justifies and permission is granted.
- Wallpaper download: WorkManager for deferred downloads, not for an immediate user action.
- Never use an always-on foreground service for cosmetic refresh.

## 7. Dependency injection

Use Hilt. Bind interfaces to implementations in module-specific DI modules. Keep API keys and secrets in backend environment variables or secure server secret storage.

## 8. Error model

Represent failures explicitly:
- `PermissionDenied`
- `LocationUnavailable`
- `NetworkUnavailable`
- `ProviderRateLimited`
- `ContentNotVerified`
- `WallpaperDestinationUnsupported`
- `WallpaperApplyFailed`
- `AodUnsupported`
- `DatabaseFailure`

Do not swallow exceptions. Convert platform exceptions to domain-safe results and provide actionable UI.

## 9. Testing strategy

- Domain unit tests for rotation, deduplication, prayer date selection and preferences.
- DAO tests with in-memory Room.
- ViewModel tests using fake repositories.
- Instrumentation tests for wallpaper application flow and permission handling.
- Device matrix tests for Samsung, Pixel, OnePlus, Xiaomi and Motorola.
- Manual tests with secure PIN/biometric lock enabled.
