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
)

@HiltViewModel
class ReminderDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ContentRepository,
    private val coordinator: RotationCoordinator,
    settings: SettingsRepository,
) : ViewModel() {
    private val id: String = checkNotNull(savedState["id"])
    private val sources = MutableStateFlow<List<ContentSource>>(emptyList())

    val state: StateFlow<DetailUiState> = combine(repo.observeContent(id), settings.settings.map { it.content }, sources) { item, prefs, src ->
        DetailUiState(loading = false, item = item, prefs = prefs, sources = src)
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
