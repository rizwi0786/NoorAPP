package app.noor.platform.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * NOOR live wallpaper ("Live lock screen").
 *
 * Why: a static lock wallpaper must be re-saved after each rotation, and unlock events are only
 * delivered while NOOR's process is alive — which OEMs often end. While a live wallpaper is set,
 * Android itself keeps this service bound, so:
 *  - every unlock is received (the app-level receiver stays registered),
 *  - the lock screen is drawn on demand with the current reminder, Hijri date and prayer times,
 *  - the next-prayer countdown is correct whenever the screen is on (redrawn once a minute while visible).
 *
 * Battery: draws only on visibility/screen/content changes and once per minute while visible; no
 * animation loop, no wake locks, nothing while the screen is off. It does not control the system
 * clock, notifications or authentication — those remain Android's.
 *
 * On the home screen (keyguard dismissed) only the pattern is drawn; the reminder belongs to the
 * lock screen, matching NOOR's static-wallpaper behaviour.
 */
@AndroidEntryPoint
class NoorLiveWallpaperService : WallpaperService() {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var wallpapers: WallpaperRepositoryImpl
    @Inject lateinit var content: ContentRepository
    @Inject lateinit var prayers: PrayerRepository
    @Inject lateinit var overlays: LockOverlayBuilder
    @Inject lateinit var overlayRenderer: ReminderOverlayRenderer
    @Inject lateinit var coordinator: app.noor.background.RotationCoordinator

    override fun onCreateEngine(): Engine = NoorEngine()

    private inner class NoorEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var width = 0
        private var height = 0
        private var visible = false
        private var drawJob: Job? = null
        private var tickJob: Job? = null
        private var base: Bitmap? = null
        private var baseKey: String? = null

        /** True from screen-off until the next unlock: the next thing the user sees is the lock screen. */
        private var lockPending = true

        /**
         * Set when we observe the device unlocked; cleared after rotating. Android 14+ freezes cached
         * apps and DEFERS context-registered broadcasts (USER_PRESENT arrives late, in batches), so
         * the engine tracks unlocks itself via its direct visibility callbacks — those are not deferred.
         */
        private var unlockedSinceRotation = false
        private var rotating: Job? = null

        private fun markUnlocked() { unlockedSinceRotation = true }

        /** Rotate once if an unlock happened since the last rotation; then redraw. */
        private fun rotateIfUnlocked() {
            if (!unlockedSinceRotation || isPreview) return
            unlockedSinceRotation = false
            if (rotating?.isActive == true) return
            rotating = scope.launch {
                runCatching { coordinator.onUnlock(fromLiveWallpaper = true) }
                requestDraw()
            }
        }

        private val keyguard by lazy { getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }

        private val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> { lockPending = true; rotateIfUnlocked(); requestDraw() }
                    Intent.ACTION_USER_PRESENT -> { lockPending = false; markUnlocked(); requestDraw() }
                    Intent.ACTION_SCREEN_ON -> requestDraw()
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(false)
            ContextCompat.registerReceiver(
                this@NoorLiveWallpaperService,
                screenReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            lockPending = keyguard.isKeyguardLocked
            // Redraw whenever anything shown on the lock screen changes.
            scope.launch {
                content.ensureSeeded()
                combine(
                    settings.settings,
                    content.observeActiveContent(),
                    prayers.observeToday(),
                    wallpapers.observeDestinationPreferences(),
                ) { _, _, _, _ -> Unit }.collect { requestDraw() }
            }
        }

        override fun onDestroy() {
            runCatching { unregisterReceiver(screenReceiver) }
            scope.cancel()
            base?.recycle(); base = null
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w; height = h
            baseKey = null
            requestDraw()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            drawJob?.cancel(); tickJob?.cancel()
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            tickJob?.cancel()
            val locked = keyguard.isKeyguardLocked
            if (!isVisible) {
                // Hidden because the user unlocked into an app/home (lock-only wallpaper), or screen off.
                if (!locked) markUnlocked()
                scope.launch { delay(1_500); if (!keyguard.isKeyguardLocked) markUnlocked() }
            } else if (!locked) {
                markUnlocked()
                lockPending = false
            }
            if (isVisible) {
                // Lock screen shown again after an unlock: show a new reminder right away.
                if (locked) { lockPending = true; rotateIfUnlocked() }
                requestDraw()
                // Keep the prayer countdown accurate while the screen is on.
                tickJob = scope.launch {
                    while (isActive) {
                        delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
                        requestDraw()
                    }
                }
            }
        }

        private fun requestDraw() {
            drawJob?.cancel()
            drawJob = scope.launch { runCatching { drawFrame() } }
        }

        private fun onLockSurface(): Boolean {
            if (isPreview) return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                if (wallpaperFlags == WallpaperManager.FLAG_LOCK) return true
                // An engine for the home screen alone never shows the lock screen.
                if (wallpaperFlags == WallpaperManager.FLAG_SYSTEM) return false
            }
            return lockPending || keyguard.isKeyguardLocked
        }

        private suspend fun drawFrame() {
            if (width <= 0 || height <= 0) return
            val lock = onLockSurface()
            val wallpaper = selectedWallpaper(lock)
            val baseBitmap = withContext(Dispatchers.Default) { ensureBase(wallpaper) }
            // The home screen carries the reminder too when the user asked for it there.
            val overlay = if (lock || settings.current().homeOverlay) overlays.build(live = true) else null
            val holder = surfaceHolder
            val canvas: Canvas = (runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: holder.lockCanvas()) ?: return
            try {
                canvas.drawBitmap(baseBitmap, 0f, 0f, null)
                overlay?.let { overlayRenderer.draw(canvas, width.toFloat(), height.toFloat(), it, baseBitmap, wallpaper) }
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        /** The lock screen's design; on the home screen, the home's own when one was chosen for it. */
        private suspend fun selectedWallpaper(lock: Boolean): Wallpaper {
            val prefs = wallpapers.observeDestinationPreferences().first()
            val home = prefs[WallpaperDestination.HOME]?.takeIf { !lock && it.lastAppliedAt != null }?.selectedWallpaperId
            val id = home ?: prefs[WallpaperDestination.LOCK]?.selectedWallpaperId ?: settings.current().previewWallpaperId
            return id?.let { WallpaperCatalog.byId(it) } ?: WallpaperCatalog.all.first()
        }

        /** The pattern is cached per (design, size); only the text overlay is redrawn each frame. */
        private fun ensureBase(w: Wallpaper): Bitmap {
            val key = "${w.id}@${width}x$height"
            base?.let { if (key == baseKey && !it.isRecycled) return it }
            base?.recycle()
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            PatternRenderer.draw(Canvas(bmp), width.toFloat(), height.toFloat(), w)
            base = bmp; baseKey = key
            return bmp
        }
    }
}
