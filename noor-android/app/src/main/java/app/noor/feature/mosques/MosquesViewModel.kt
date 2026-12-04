package app.noor.feature.mosques

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.noor.data.places.NearbyPlacesRepository
import app.noor.data.prefs.SettingsRepository
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.NoorResult
import app.noor.domain.places.NearbyResult
import app.noor.platform.location.LocationDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MosquesPhase { LOCATING, SEARCHING, NEED_LOCATION, ERROR, READY }

data class MosquesUi(
    val phase: MosquesPhase = MosquesPhase.LOCATING,
    val result: NearbyResult? = null,
    /** Showing an earlier search while fresh data loads. */
    val refreshing: Boolean = false,
    /** Famous mosques & dargahs still loading. */
    val notablePending: Boolean = false,
    val originLat: Double = 0.0,
    val originLng: Double = 0.0,
    /** Only "approximate location" was granted: distances can be off by a few km. */
    val approximate: Boolean = false,
    /** Label of the saved (manual / last known) city, offered when location is not allowed. */
    val savedCity: String? = null,
    /** True when results are around the saved city rather than the live position. */
    val fromSavedCity: Boolean = false,
    val numerals: ClockNumerals = ClockNumerals.LOCALE,
    /** Google Places is configured (fast, with photos); otherwise the free OpenStreetMap service. */
    val google: Boolean = false,
)

@HiltViewModel
class MosquesViewModel @Inject constructor(
    private val repo: NearbyPlacesRepository,
    private val location: LocationDataSource,
    private val settings: SettingsRepository,
    private val google: app.noor.data.places.GooglePlacesSource,
) : ViewModel() {
    /** Loads a Google place photo (memory-cached), for the thumbnails. */
    suspend fun photo(ref: String): android.graphics.Bitmap? = google.photo(ref)

    private val _state = MutableStateFlow(MosquesUi(google = google.configured))
    val state: StateFlow<MosquesUi> = _state
    private var job: Job? = null

    init { load() }

    fun hasPermission() = location.hasForegroundPermission()

    /** Live position when allowed; otherwise asks for permission (or offers the saved city). */
    fun load(force: Boolean = false) {
        job?.cancel()
        job = viewModelScope.launch {
            val s = settings.current()
            _state.update {
                it.copy(savedCity = s.location?.label, numerals = s.clock.numerals, approximate = location.hasForegroundPermission() && !location.hasPrecisePermission())
            }
            if (!location.hasForegroundPermission()) {
                _state.update { it.copy(phase = MosquesPhase.NEED_LOCATION) }
                return@launch
            }
            if (_state.value.result == null) _state.update { it.copy(phase = MosquesPhase.LOCATING) }
            when (val r = location.currentLocation(precise = true)) {
                is NoorResult.Ok -> search(r.value.latitude, r.value.longitude, force, fromSaved = false)
                is NoorResult.Err -> {
                    val saved = s.location
                    if (saved != null) search(saved.latitude, saved.longitude, force, fromSaved = true)
                    else _state.update { it.copy(phase = MosquesPhase.NEED_LOCATION) }
                }
            }
        }
    }

    fun useSavedCity() {
        job?.cancel()
        job = viewModelScope.launch {
            val saved = settings.current().location ?: return@launch
            search(saved.latitude, saved.longitude, force = false, fromSaved = true)
        }
    }

    private suspend fun search(lat: Double, lng: Double, force: Boolean, fromSaved: Boolean) {
        _state.update {
            it.copy(
                phase = if (it.result != null) MosquesPhase.READY else MosquesPhase.SEARCHING,
                refreshing = it.result != null, fromSavedCity = fromSaved, originLat = lat, originLng = lng,
            )
        }
        try {
            repo.search(lat, lng, force).collect { u ->
                _state.update {
                    it.copy(phase = MosquesPhase.READY, result = u.result, refreshing = u.stale, notablePending = u.notablePending)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep showing what we have (cached results) if anything; otherwise an error.
            _state.update {
                if (it.result != null) it.copy(phase = MosquesPhase.READY, refreshing = false, notablePending = false)
                else it.copy(phase = MosquesPhase.ERROR)
            }
        }
    }
}
