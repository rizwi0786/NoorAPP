package app.noor.platform.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.FileProvider
import app.noor.domain.model.NoorError
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperApplyResult
import app.noor.domain.model.WallpaperDestination
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Wraps [WallpaperManager] behind a testable interface (03 §4 "platform APIs must be wrapped"). */
interface WallpaperPlatformDataSource {
    fun isSupported(): Boolean
    /** True when the lock screen currently has no wallpaper of its own and mirrors home. */
    fun lockMirrorsHome(): Boolean
    suspend fun render(wallpaper: Wallpaper, overlay: ReminderOverlayRenderer.Overlay?): Bitmap
    suspend fun apply(bitmap: Bitmap, destination: WallpaperDestination): WallpaperApplyResult
    /** System wallpaper picker fallback for destinations the API/OEM cannot target. */
    suspend fun systemPickerIntent(bitmap: Bitmap): Intent?
    /** True when NOOR's live wallpaper is what the lock screen currently shows. */
    fun isNoorLiveOnLock(): Boolean
    /** True when NOOR's live wallpaper is what the home screen currently shows. */
    fun isNoorLiveOnHome(): Boolean
    /** Android's id of the lock screen's own wallpaper; negative when it has none and shows the home one. */
    fun lockId(): Int
    /** Takes away the lock screen's own wallpaper, so it shows the home one (the live wallpaper, when that is set). */
    suspend fun clearLock(): Boolean
    /** Puts the phone's own default wallpaper back on the home screen. False when the phone refuses. */
    suspend fun clearHome(): Boolean
    /** Opens Android's live-wallpaper preview for NOOR (the user picks lock/home there). */
    fun liveWallpaperIntent(): Intent
}

@Singleton
class AndroidWallpaperPlatform @Inject constructor(
    @ApplicationContext private val context: Context,
    private val overlayRenderer: ReminderOverlayRenderer,
) : WallpaperPlatformDataSource {

    private val manager: WallpaperManager get() = WallpaperManager.getInstance(context)

    override fun isSupported(): Boolean = manager.isWallpaperSupported && manager.isSetWallpaperAllowed

    override fun lockMirrorsHome(): Boolean = runCatching { manager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0 }.getOrDefault(false)

    private fun screenSize(): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = DisplayMetrics()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }

    override suspend fun render(wallpaper: Wallpaper, overlay: ReminderOverlayRenderer.Overlay?): Bitmap = withContext(Dispatchers.Default) {
        val (w, h) = screenSize()
        val width = minOf(w, h).coerceIn(720, 1600)
        val height = (width * (maxOf(w, h).toFloat() / minOf(w, h))).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        PatternRenderer.draw(canvas, width.toFloat(), height.toFloat(), wallpaper)
        overlay?.let { overlayRenderer.draw(canvas, width.toFloat(), height.toFloat(), it, bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false), wallpaper) }
        bitmap
    }

    override suspend fun apply(bitmap: Bitmap, destination: WallpaperDestination): WallpaperApplyResult = withContext(Dispatchers.IO) {
        if (!manager.isWallpaperSupported) return@withContext WallpaperApplyResult.NeedsSystemPicker(NoorError.WallpaperDestinationUnsupported(destination))
        if (!manager.isSetWallpaperAllowed) return@withContext WallpaperApplyResult.Failed(NoorError.PermissionDenied)
        val flags = when (destination) {
            WallpaperDestination.LOCK -> WallpaperManager.FLAG_LOCK
            WallpaperDestination.HOME -> WallpaperManager.FLAG_SYSTEM
            WallpaperDestination.BOTH -> WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
        }
        try {
            val id = manager.setBitmap(bitmap, null, true, flags)
            // setBitmap returns 0 when the platform did not confirm the change.
            if (id > 0) return@withContext WallpaperApplyResult.Success(destination.targets)
            if (destination == WallpaperDestination.BOTH) {
                // Some OEMs reject the combined mask; try each destination separately.
                val applied = mutableSetOf<WallpaperDestination>()
                if (manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM) > 0) applied += WallpaperDestination.HOME
                if (manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK) > 0) applied += WallpaperDestination.LOCK
                return@withContext when {
                    applied.size == 2 -> WallpaperApplyResult.Success(applied)
                    applied.isNotEmpty() -> WallpaperApplyResult.Partial(applied, destination.targets - applied)
                    else -> WallpaperApplyResult.NeedsSystemPicker(NoorError.WallpaperDestinationUnsupported(destination))
                }
            }
            WallpaperApplyResult.NeedsSystemPicker(NoorError.WallpaperDestinationUnsupported(destination))
        } catch (e: SecurityException) {
            WallpaperApplyResult.Failed(NoorError.PermissionDenied)
        } catch (e: IOException) {
            WallpaperApplyResult.Failed(NoorError.WallpaperApplyFailed(e.message))
        } catch (e: RuntimeException) {
            // OEM System UI failures surface as runtime exceptions; offer the system picker.
            WallpaperApplyResult.NeedsSystemPicker(NoorError.WallpaperApplyFailed(e.message))
        }
    }

    private fun isNoor(info: android.app.WallpaperInfo?): Boolean =
        info?.component?.let { it.packageName == context.packageName && it.className == NoorLiveWallpaperService::class.java.name } == true

    override fun isNoorLiveOnLock(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            isNoor(manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK)) ||
                (manager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0 && isNoor(manager.wallpaperInfo))
        } else {
            // Before Android 14 a live wallpaper shows on the lock screen unless it has its own static one.
            isNoor(manager.wallpaperInfo) && manager.getWallpaperId(WallpaperManager.FLAG_LOCK) < 0
        }
    }.getOrDefault(false)

    override fun isNoorLiveOnHome(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) isNoor(manager.getWallpaperInfo(WallpaperManager.FLAG_SYSTEM)) else isNoor(manager.wallpaperInfo)
    }.getOrDefault(false)

    override fun lockId(): Int = runCatching { manager.getWallpaperId(WallpaperManager.FLAG_LOCK) }.getOrDefault(-1)

    override suspend fun clearLock(): Boolean = withContext(Dispatchers.IO) {
        runCatching { manager.clear(WallpaperManager.FLAG_LOCK); true }.getOrDefault(false)
    }

    override suspend fun clearHome(): Boolean = withContext(Dispatchers.IO) {
        runCatching { manager.clear(WallpaperManager.FLAG_SYSTEM); true }.getOrDefault(false)
    }

    override fun liveWallpaperIntent(): Intent =
        Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            android.content.ComponentName(context, NoorLiveWallpaperService::class.java),
        )

    override suspend fun systemPickerIntent(bitmap: Bitmap): Intent? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "wallpapers").apply { mkdirs() }
        val file = File(dir, "noor_picker.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val crop = runCatching { manager.getCropAndSetWallpaperIntent(uri) }.getOrNull()
        (crop ?: Intent(Intent.ACTION_ATTACH_DATA).apply {
            setDataAndType(uri, "image/png")
            putExtra("mimeType", "image/png")
        }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
