package app.noor.feature.wallpapers

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.model.DestinationPreference
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperApplyResult
import app.noor.domain.model.WallpaperCategory
import app.noor.domain.model.WallpaperDestination
import app.noor.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Gallery filter: null category = all; FAVOURITES is a pseudo-filter. */
data class GalleryFilter(val category: WallpaperCategory? = null, val favourites: Boolean = false, val amoledOnly: Boolean = false)

data class GalleryUiState(
    val filter: GalleryFilter = GalleryFilter(),
    val items: List<Pair<Wallpaper, Boolean>> = emptyList(),
    val destinations: Map<WallpaperDestination, DestinationPreference> = emptyMap(),
    /** NOOR's live wallpaper is on the home screen: it shows the lock screen's design unless one was chosen for home. */
    val liveOnHome: Boolean = false,
) {
    /** What NOOR shows on the home screen, or null when the home screen is not NOOR's. */
    val homeId: String?
        get() = destinations[WallpaperDestination.HOME]?.selectedWallpaperId
            ?: destinations[WallpaperDestination.LOCK]?.selectedWallpaperId.takeIf { liveOnHome }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WallpaperGalleryViewModel @Inject constructor(private val repo: WallpaperRepositoryImpl) : ViewModel() {
    private val filter = MutableStateFlow(GalleryFilter())
    private val liveOnHome = MutableStateFlow(false)
    val state: StateFlow<GalleryUiState> = combine(
        filter,
        filter.flatMapLatest { f -> repo.observeCatalog(f.category, f.amoledOnly, f.favourites) },
        repo.observeDestinationPreferences(),
        liveOnHome,
    ) { f, items, d, live -> GalleryUiState(f, items, d, live) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GalleryUiState())

    fun setCategory(c: WallpaperCategory?) { filter.value = filter.value.copy(category = c, favourites = false) }
    fun setFavourites() { filter.value = GalleryFilter(favourites = true) }
    fun toggleFavourite(id: String, fav: Boolean) = viewModelScope.launch { repo.setFavourite(id, fav) }
    fun byId(id: String?) = id?.let { repo.byId(it) }
    suspend fun addPhoto(context: android.content.Context, uri: android.net.Uri) = repo.addPhoto(context, uri)
    fun deletePhoto(id: String) = repo.deletePhoto(id)

    /** Asks Android what is on the home screen now: it can change outside the app. */
    fun refresh() { liveOnHome.value = repo.isLiveOnHome() }

    /** Takes NOOR off the home screen; [done] hears whether the phone allowed it. */
    fun removeFromHome(done: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = runCatching { repo.removeFromHome() }.getOrDefault(false)
        refresh()
        done(ok)
    }
}

sealed interface ApplyState {
    data object Idle : ApplyState
    data object Applying : ApplyState
    data class Done(val result: WallpaperApplyResult, val destination: WallpaperDestination) : ApplyState
    data class Picker(val intent: Intent) : ApplyState
    data class Live(val intent: Intent) : ApplyState
}

data class DetailUiState(
    val wallpaper: Wallpaper? = null,
    val favourite: Boolean = false,
    val destinations: Map<WallpaperDestination, DestinationPreference> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    val active: ContentWithUserState? = null,
    val apply: ApplyState = ApplyState.Idle,
    val lockMirrorsHome: Boolean = false,
    val supported: Boolean = true,
    val liveOnLock: Boolean = false,
)

@HiltViewModel
class WallpaperDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: WallpaperRepositoryImpl,
    private val settings: SettingsRepository,
    content: ContentRepository,
) : ViewModel() {
    private val id: String = checkNotNull(savedState["id"])
    private val apply = MutableStateFlow<ApplyState>(ApplyState.Idle)

    val state: StateFlow<DetailUiState> = combine(
        repo.observeCatalog(null, false, false).map { list -> list.firstOrNull { it.first.id == id } },
        repo.observeDestinationPreferences(),
        settings.settings,
        content.observeActiveContent(),
        apply,
    ) { pair, d, s, active, a ->
        DetailUiState(pair?.first, pair?.second ?: false, d, s, active, a, repo.lockMirrorsHome(), repo.isSupported(), repo.isLiveOnLock())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState(wallpaper = repo.byId(id)))

    fun toggleFavourite() = viewModelScope.launch { repo.setFavourite(id, !state.value.favourite) }
    fun setOverlay(on: Boolean) = viewModelScope.launch { settings.setLockReminderOverlay(on) }
    fun setHomeOverlay(on: Boolean) = viewModelScope.launch { settings.setHomeOverlay(on); runCatching { repo.homeOverlayChanged() } }

    fun apply(destination: WallpaperDestination) = viewModelScope.launch {
        apply.value = ApplyState.Applying
        settings.setPreviewWallpaper(id)
        val result = repo.apply(id, destination)
        apply.value = if (result is WallpaperApplyResult.NeedsSystemPicker) {
            repo.systemPickerIntent(id)?.let { ApplyState.Picker(it) } ?: ApplyState.Done(result, destination)
        } else ApplyState.Done(result, destination)
    }

    fun openPickerFallback() = viewModelScope.launch {
        repo.systemPickerIntent(id)?.let { apply.value = ApplyState.Picker(it) }
    }

    fun applyLive() = viewModelScope.launch {
        apply.value = ApplyState.Live(repo.prepareLive(id))
    }

    fun consume() { apply.value = ApplyState.Idle }

    fun deletePhoto() = repo.deletePhoto(id)
}
