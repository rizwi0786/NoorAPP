package app.noor.platform.nightclock

import android.service.dreams.DreamService
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.noor.data.prefs.SettingsRepository
import app.noor.platform.wallpaper.LockOverlayBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * "NOOR Night Clock" screensaver (Android screen saver / Daydream). Android starts it by itself while
 * the phone is charging or docked, once the user picks it in Settings → Display → Screen saver.
 *
 * Non-interactive (a touch wakes the phone as usual) and full screen. It stays at the phone's
 * brightness unless the user lets the phone dim it.
 */
@AndroidEntryPoint
class NoorDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    @Inject lateinit var builder: LockOverlayBuilder
    @Inject lateinit var settings: SettingsRepository

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        // Bright until the setting is read: the look the clock opens with is the one that stays.
        isScreenBright = true
        // Owners must be in place before the view is attached (setContentView attaches it at once,
        // because the dream window already exists), or Compose cannot find a lifecycle and crashes.
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@NoorDreamService)
            setViewTreeSavedStateRegistryOwner(this@NoorDreamService)
            setViewTreeViewModelStoreOwner(this@NoorDreamService)
            setContent {
                val model by rememberNightClock(builder)
                // "Keep the screensaver bright" in Night Clock settings. Off hands the dimming back to the phone.
                val bright by remember { settings.settings.map { it.aod.dreamBright }.distinctUntilChanged() }.collectAsState(initial = true)
                LaunchedEffect(bright) { isScreenBright = bright }
                NightClockFace(model, Modifier.fillMaxSize())
            }
        }
        window.decorView.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
            it.setViewTreeViewModelStoreOwner(this)
        }
        setContentView(view)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }
}
