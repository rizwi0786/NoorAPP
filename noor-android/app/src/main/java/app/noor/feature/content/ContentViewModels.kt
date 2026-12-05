package app.noor.feature.content

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.noor.BuildConfig
import app.noor.background.RotationCoordinator
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.ContentCategory
import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentSelectionPreferences
import app.noor.domain.model.ContentSource
import app.noor.domain.model.ContentWithUserState
import app.noor.domain.repository.ContentQuery
import app.noor.domain.repository.ContentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val loading: Boolean = true,
    val query: ContentQuery = ContentQuery(),
    val items: List<ContentWithUserState> = emptyList(),
    val categories: List<ContentCategory> = emptyList(),
    val prefs: ContentSelectionPreferences = ContentSelectionPreferences(),
    val showsUnreviewed: Boolean = BuildConfig.ALLOW_UNREVIEWED_CONTENT,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val repo: ContentRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val query = MutableStateFlow(ContentQuery())

    private val items = query.debounce(150).flatMapLatest { repo.observeLibrary(it) }

    val state: StateFlow<LibraryUiState> = combine(query, items, repo.observeCategories(), settings.settings.map { it.content }) { q, list, cats, prefs ->
        LibraryUiState(loading = false, query = q, items = list, categories = cats, prefs = prefs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init { viewModelScope.launch { repo.ensureSeeded() } }

    fun setFilter(f: ContentFilter) { query.value = query.value.copy(filter = f) }
    fun setSearch(s: String) { query.value = query.value.copy(search = s) }
    fun setCategory(id: String?) { query.value = query.value.copy(categoryId = id) }
    fun toggleFavouritesOnly() { query.value = query.value.copy(favouritesOnly = !query.value.favouritesOnly) }
    fun toggleShowHidden() { query.value = query.value.copy(includeHidden = !query.value.includeHidden) }
}

data class DetailUiState(
    val loading: Boolean = true,
    val item: ContentWithUserState? = null,
    val prefs: ContentSelectionPreferences = ContentSelectionPreferences(),
    val sources: List<ContentSource> = emptyList(),
    /** The user's reminder fonts, used for the share image too. */
    val fonts: app.noor.ui.theme.QuoteFontPrefs = app.noor.ui.theme.QuoteFontPrefs(),
    /** The lock-screen wallpaper (else NOOR's first design): the "Wallpaper" look of the share image. */
    val wallpaper: app.noor.domain.model.Wallpaper? = null,
)

@HiltViewModel
class ReminderDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ContentRepository,
    private val coordinator: RotationCoordinator,
    settings: SettingsRepository,
    wallpapers: app.noor.data.repository.WallpaperRepositoryImpl,
) : ViewModel() {
    private val id: String = checkNotNull(savedState["id"])
    private val sources = MutableStateFlow<List<ContentSource>>(emptyList())

    val state: StateFlow<DetailUiState> = combine(repo.observeContent(id), settings.settings, sources, wallpapers.observeDestinationPreferences()) { item, s, src, dest ->
        val wallpaperId = dest[app.noor.domain.model.WallpaperDestination.LOCK]?.selectedWallpaperId ?: s.previewWallpaperId
        DetailUiState(
            loading = false, item = item, prefs = s.content, sources = src, fonts = s.quoteFonts,
            wallpaper = wallpaperId?.let { wallpapers.byId(it) } ?: wallpapers.catalog().first(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    init { viewModelScope.launch { sources.value = repo.sources() } }

    fun toggleFavourite() = viewModelScope.launch { state.value.item?.let { repo.setFavourite(id, !it.isFavourite) } }
    fun toggleHidden() = viewModelScope.launch { state.value.item?.let { repo.setHidden(id, !it.isHidden) } }
    fun showNow() = viewModelScope.launch {
        repo.setActive(id)
        coordinator.refreshWallpapers(app.noor.domain.model.RotationEventSource.MANUAL, contentChanged = true)
    }
    fun report(reason: String, note: String) = viewModelScope.launch { repo.reportIssue(id, reason, note) }
}
