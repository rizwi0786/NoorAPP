# 08 — Android Integration and Compatibility

## 1. Wallpaper destination support

Use Android `WallpaperManager` and its supported destination flags:
- `WallpaperManager.FLAG_SYSTEM` = home/system wallpaper.
- `WallpaperManager.FLAG_LOCK` = lock-screen wallpaper.
- Both flags together = request both destinations where supported.

The relevant `setBitmap` / `setStream` overloads accept a `which` destination bitmask on supported API levels and require `SET_WALLPAPER`. Confirm the exact overload and min API in the compile SDK reference.

Conceptual implementation:

```kotlin
val destinationFlags = when (destination) {
    WallpaperDestination.LOCK -> WallpaperManager.FLAG_LOCK
    WallpaperDestination.HOME -> WallpaperManager.FLAG_SYSTEM
    WallpaperDestination.BOTH ->
        WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
}

wallpaperManager.setStream(
    inputStream,
    visibleCropHint,
    true,
    destinationFlags
)
```

This is illustrative. Use a worker thread/IO dispatcher, close streams, validate bitmap dimensions and handle `IOException`, `SecurityException`, unsupported OEM behaviour and user cancellation.

For a user-selected image or destination that cannot be applied directly, use Android's supported wallpaper picker/system UI flow where available. Do not claim success until the platform confirms success.

Keep lock and home preferences independent. `BOTH` is a one-time application action; after that, users may choose separate images and rotation.

## 2. Unlock detection

`Intent.ACTION_USER_PRESENT` is the system broadcast indicating the user is present after wake/keyguard dismissal. It is protected by the system.

Important limits:
- Broadcast delivery is not a durable job queue.
- A process that is not running may not receive a dynamically registered event.
- Background execution limits and OEM battery policies vary.
- Do not keep a foreground service alive solely to receive unlock events.
- Do not claim every unlock is guaranteed on all Android devices.

Implementation policy:
1. Use a receiver registration strategy permitted by supported Android versions.
2. Keep receiver work tiny; enqueue/perform only a quick local update.
3. Reconcile when the app next enters foreground.
4. Persist last rotation timestamp and event ID/state to avoid duplicates.
5. If a broadcast is missed, rotate at most once on next reconciliation rather than replaying all missed unlocks.
6. Provide scheduled/manual fallback and explain best-effort behaviour in settings.
7. Test with process killed, Doze, battery saver, reboot and OEM battery restrictions.

## 3. Lock screen and Keyguard

A normal third-party app cannot replace the secure system Keyguard. `setShowWhenLocked(true)` allows an Activity to be shown over the lock screen in specific scenarios; it does not grant ownership of Keyguard or permission to bypass authentication.

Never:
- Capture PIN/password/pattern.
- Overlay fake authentication.
- intercept biometric flow.
- Disable device security.
- Misrepresent an Activity as the system's secure lock screen.

The in-app lock-screen preview is a preview, not proof that arbitrary Compose UI can be drawn on every manufacturer's lock screen.

## 4. AOD

AOD is controlled by Android/OEM System UI and display power policy. Third-party applications cannot universally draw arbitrary UI in the genuine AOD surface.

V1:
- Provide an AOD-inspired preview and AMOLED design.
- Show only what is supported by the device/OEM.
- Do not use a wake lock to keep screen on.
- Do not create an always-on Activity and call it true AOD.
- Maintain a device capability matrix and OEM-specific integrations only where public, documented and permitted.

## 5. Location

Request foreground location when user enables prayer location:
- `ACCESS_COARSE_LOCATION`
- `ACCESS_FINE_LOCATION` only if necessary and user chooses precise access.

Approximate location should still work. Prayer time can be less precise; explain this and provide manual adjustment/city fallback.

Do not request `ACCESS_BACKGROUND_LOCATION` for daily prayer calculation. Get a one-shot foreground fix and cache the location label/coordinates according to privacy policy. Refresh when app opens or user requests it, not continuously.

## 6. Notifications and exact alarms

Prayer notifications are optional and opt-in.
- Ask notification permission contextually on Android versions that require it.
- Use inexact alarms/WorkManager when acceptable.
- Exact alarms require special permission and must be justified as a genuinely time-critical user-facing feature. Check current Play policy.
- Do not use `USE_EXACT_ALARM` casually.
- Rebuild schedule after timezone/date changes and reboot where required.
- Provide a test notification and disable controls.

## 7. Time and locale changes

Handle:
- Device time changed.
- Timezone changed.
- Locale changed.
- Date rollover.
- Reboot.
- User changes 12/24-hour preference.

Clock must read system time. Prayer schedules must be recomputed/reloaded for new local date/timezone.

## 8. OEM test matrix

Test at minimum:
- Pixel Android 13+ and latest available stable.
- Samsung One UI current and previous major.
- OnePlus/OxygenOS.
- Xiaomi/HyperOS.
- Motorola near-stock Android.

Record:
- Wallpaper lock-only result.
- Wallpaper home-only result.
- Wallpaper both result.
- Whether separate wallpapers are retained.
- Unlock broadcast behaviour.
- Background restrictions.
- Notification delivery.
- AOD capability and fallback.

## 9. Permissions baseline

Only request as needed:
- `SET_WALLPAPER` (normal permission, for applying wallpaper).
- `ACCESS_COARSE_LOCATION`.
- `ACCESS_FINE_LOCATION` (optional, if justified).
- `POST_NOTIFICATIONS` (only if reminders enabled on applicable OS).
- `RECEIVE_BOOT_COMPLETED` only if needed to restore eligible schedules.
- Exact alarm permission only after product/policy review.

Do not request overlay, accessibility, background location, storage-wide access or notification-listener permissions for core NOOR functionality.
