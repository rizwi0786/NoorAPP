package app.noor.feature.prayer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.noor.data.prefs.AppSettings
import app.noor.data.prefs.SettingsRepository
import app.noor.data.repository.PrayerRepositoryImpl
import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.HighLatitudeRule
import app.noor.domain.model.LocationMode
import app.noor.domain.model.LocationSnapshot
import app.noor.domain.model.NoorError
import app.noor.domain.model.NoorResult
import app.noor.domain.model.PrayerDaySchedule
import app.noor.domain.model.PrayerName
import app.noor.domain.repository.PrayerRefreshReason
import app.noor.notifications.PrayerReminderScheduler
import app.noor.platform.location.City
import app.noor.platform.location.LocationDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

data class PrayerUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val today: PrayerDaySchedule? = null,
    val tomorrow: PrayerDaySchedule? = null,
    val sun: app.noor.domain.prayer.PrayerTimeCalculator.SunTimes? = null,
    val adjustments: Map<PrayerName, Int> = emptyMap(),
    val locating: Boolean = false,
    val error: NoorError? = null,
)

/** Suggests — never silently applies — a method commonly used in the user's region. */
fun suggestedMethod(timezoneId: String?): CalculationMethod = when {
    timezoneId == null -> CalculationMethod.MUSLIM_WORLD_LEAGUE
    timezoneId in setOf("Asia/Karachi", "Asia/Kolkata", "Asia/Dhaka", "Asia/Kabul", "Asia/Colombo", "Asia/Kathmandu") -> CalculationMethod.KARACHI
    timezoneId == "Asia/Riyadh" || timezoneId == "Asia/Aden" -> CalculationMethod.UMM_AL_QURA
    timezoneId in setOf("Africa/Cairo", "Africa/Khartoum", "Africa/Tripoli", "Asia/Damascus", "Asia/Beirut", "Asia/Amman", "Asia/Baghdad") -> CalculationMethod.EGYPTIAN
    timezoneId.startsWith("America/") -> CalculationMethod.ISNA
    timezoneId == "Asia/Dubai" || timezoneId == "Asia/Muscat" -> CalculationMethod.DUBAI
    timezoneId == "Asia/Kuwait" || timezoneId == "Asia/Bahrain" -> CalculationMethod.KUWAIT
    timezoneId == "Asia/Qatar" -> CalculationMethod.QATAR
    timezoneId in setOf("Asia/Singapore", "Asia/Kuala_Lumpur", "Asia/Jakarta", "Asia/Makassar", "Asia/Brunei") -> CalculationMethod.SINGAPORE
    timezoneId == "Europe/Istanbul" -> CalculationMethod.TURKEY
    timezoneId == "Asia/Tehran" -> CalculationMethod.TEHRAN
    else -> CalculationMethod.MUSLIM_WORLD_LEAGUE
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PrayerViewModel @Inject constructor(
    private val repo: PrayerRepositoryImpl,
    private val settings: SettingsRepository,
    private val location: LocationDataSource,
    private val reminders: PrayerReminderScheduler,
) : ViewModel() {

    private val transient = MutableStateFlow(PrayerUiState())

    private val today = repo.observeToday()
    private val tomorrow = today.flatMapLatest { t -> flow { emit(t?.let { repo.schedule(it.date.plusDays(1)) to repo.sunTimes(it.date) }) } }

    val state: StateFlow<PrayerUiState> = combine(settings.settings, today, tomorrow, repo.observeAdjustments(), transient) { s, t, tm, adj, tr ->
        tr.copy(loading = false, settings = s, today = t, tomorrow = tm?.first, sun = tm?.second, adjustments = adj)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrayerUiState())

    fun hasLocationPermission() = location.hasForegroundPermission()

    fun useDeviceLocation() = viewModelScope.launch {
        transient.value = transient.value.copy(locating = true, error = null)
        when (val r = location.currentLocation()) {
            is NoorResult.Ok -> { repo.setLocation(r.value); afterChange() ; transient.value = transient.value.copy(locating = false) }
            is NoorResult.Err -> transient.value = transient.value.copy(locating = false, error = r.error)
        }
    }

    fun setCity(city: City) = viewModelScope.launch {
        repo.setLocation(LocationSnapshot(city.latitude, city.longitude, city.label, city.timezone, LocationMode.MANUAL_CITY, System.currentTimeMillis()))
        afterChange()
    }

    fun setCoordinates(lat: Double, lng: Double, tz: String?) = viewModelScope.launch {
        val zone = tz?.takeIf { runCatching { ZoneId.of(it) }.isSuccess } ?: ZoneId.systemDefault().id
        repo.setLocation(LocationSnapshot(lat, lng, "%.2f°, %.2f°".format(java.util.Locale.US, lat, lng), zone, LocationMode.MANUAL_COORDINATES, System.currentTimeMillis()))
        afterChange()
    }

    fun clearLocation() = viewModelScope.launch { repo.clearLocation(); reminders.cancel() }

    fun setMethod(m: CalculationMethod) = viewModelScope.launch { settings.updatePrayer { it.copy(method = m, methodChosenByUser = true) }; afterChange() }
    fun setSchool(s: AsrSchool) = viewModelScope.launch { settings.updatePrayer { it.copy(asrSchool = s) }; afterChange() }
    fun setHighLatitude(r: HighLatitudeRule) = viewModelScope.launch { settings.updatePrayer { it.copy(highLatitudeRule = r) }; afterChange() }

    fun adjust(p: PrayerName, delta: Int) = viewModelScope.launch {
        val current = state.value.adjustments[p] ?: 0
        repo.setAdjustment(p, current + delta)
        afterChange()
    }

    fun resetAdjustments() = viewModelScope.launch { repo.resetAdjustments(); afterChange() }

    fun setNotifications(enabled: Boolean) = viewModelScope.launch {
        settings.updatePrayer { it.copy(notificationsEnabled = enabled) }
        if (enabled) reminders.scheduleNext() else reminders.cancel()
    }

    fun toggleNotify(p: PrayerName) = viewModelScope.launch {
        settings.updatePrayer { s -> s.copy(notifyPrayers = if (p in s.notifyPrayers) s.notifyPrayers - p else s.notifyPrayers + p) }
        reminders.scheduleNext()
    }

    fun testNotification() = reminders.showTest()

    fun refresh() = viewModelScope.launch {
        val loc = state.value.settings.location
        if (loc?.mode == LocationMode.DEVICE && location.hasForegroundPermission()) useDeviceLocation().join()
        repo.refresh(PrayerRefreshReason.USER_REQUEST)
    }

    fun clearError() { transient.value = transient.value.copy(error = null) }

    private suspend fun afterChange() {
        repo.refresh(PrayerRefreshReason.SETTINGS_CHANGED)
        reminders.scheduleNext()
    }
}
