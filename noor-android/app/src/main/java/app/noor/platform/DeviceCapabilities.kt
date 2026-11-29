package app.noor.platform

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import app.noor.platform.location.LocationDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class AodSupport { THIRD_PARTY_NOT_SUPPORTED }

/** Honest device capability snapshot surfaced on the AOD and Diagnostics screens (08 §4, §8). */
data class DeviceCompatibility(
    val manufacturer: String,
    val model: String,
    val sdkInt: Int,
    val release: String,
    val wallpaperSupported: Boolean,
    val setWallpaperAllowed: Boolean,
    val separateLockWallpaper: Boolean,
    /** null when the OEM does not expose the setting to apps. */
    val systemAodEnabled: Boolean?,
    val aodSupport: AodSupport,
    val locationPermission: Boolean,
    val oemBatteryNote: Boolean,
)

@Singleton
class DeviceCapabilities @Inject constructor(
    @ApplicationContext private val context: Context,
    private val location: LocationDataSource,
) {
    fun snapshot(): DeviceCompatibility {
        val wm = WallpaperManager.getInstance(context)
        val maker = Build.MANUFACTURER.orEmpty()
        return DeviceCompatibility(
            manufacturer = maker.replaceFirstChar { it.uppercase() },
            model = Build.MODEL.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            release = Build.VERSION.RELEASE.orEmpty(),
            wallpaperSupported = wm.isWallpaperSupported,
            setWallpaperAllowed = wm.isSetWallpaperAllowed,
            separateLockWallpaper = runCatching { wm.getWallpaperId(WallpaperManager.FLAG_LOCK) >= 0 }.getOrDefault(false),
            systemAodEnabled = readAodSetting(),
            // No public API lets third-party apps render inside the genuine AOD surface.
            aodSupport = AodSupport.THIRD_PARTY_NOT_SUPPORTED,
            locationPermission = location.hasForegroundPermission(),
            // OEMs known for aggressive background restrictions affecting best-effort unlock delivery.
            oemBatteryNote = maker.lowercase() in setOf("xiaomi", "redmi", "poco", "oppo", "vivo", "realme", "oneplus", "huawei", "honor", "samsung", "tecno", "infinix"),
        )
    }

    /** "doze_always_on" is readable on AOSP-like builds; many OEMs hide it, so null = unknown. */
    private fun readAodSetting(): Boolean? = runCatching {
        Settings.Secure.getInt(context.contentResolver, "doze_always_on") == 1
    }.getOrNull()
}
