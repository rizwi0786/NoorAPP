package app.noor.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.noor.domain.model.AodPreferences
import app.noor.domain.model.AppLanguage
import app.noor.domain.model.AsrSchool
import app.noor.domain.model.CalculationMethod
import app.noor.domain.model.ClockAlignment
import app.noor.domain.model.ClockFont
import app.noor.domain.model.ClockNumerals
import app.noor.domain.model.ClockPosition
import app.noor.domain.model.ClockPreferences
import app.noor.domain.model.ClockStyle
import app.noor.domain.model.ContentFilter
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentSelectionPreferences
import app.noor.domain.model.HighLatitudeRule
import app.noor.domain.model.LocationMode
import app.noor.domain.model.LocationSnapshot
import app.noor.domain.model.NightClockMode
import app.noor.domain.model.NightClockSize
import app.noor.domain.model.NightColor
import app.noor.domain.model.NightDialStyle
import app.noor.domain.model.NightDigitalStyle
import app.noor.domain.model.PrayerName
import app.noor.domain.model.PreviewElements
import app.noor.domain.model.RotationInterval
import app.noor.domain.model.RotationTrigger
import app.noor.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.noorDataStore: DataStore<Preferences> by preferencesDataStore(name = "noor_settings")

data class PrayerSettings(
    val method: CalculationMethod = CalculationMethod.MUSLIM_WORLD_LEAGUE,
    val asrSchool: AsrSchool = AsrSchool.STANDARD,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT,
    val methodChosenByUser: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val notifyPrayers: Set<PrayerName> = setOf(PrayerName.FAJR, PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA),
    /** One quiet reminder in the evening while a prayer of the day is not ticked; only for those who use the tracker. */
    val streakReminder: Boolean = true,
    /** Suhoor and iftar times with the fasting list: by itself in Ramadan, or always, or never. */
    val ramadanMode: RamadanMode = RamadanMode.AUTO,
)

enum class RamadanMode {
    AUTO, ON, OFF;

    /** Whether the fasting card and the widget line show in Hijri month [month] (Ramadan is the 9th). */
    fun active(month: Int): Boolean = this == ON || (this == AUTO && month == 9)
}

data class AppSettings(
    val onboardingComplete: Boolean = false,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val reducedMotion: Boolean = false,
    val content: ContentSelectionPreferences = ContentSelectionPreferences(),
    val clock: ClockPreferences = ClockPreferences(),
    val prayer: PrayerSettings = PrayerSettings(),
    val location: LocationSnapshot? = null,
    val preview: PreviewElements = PreviewElements(),
    val aod: AodPreferences = AodPreferences(),
    val previewWallpaperId: String? = null,
    /** Bake the active reminder into the lock wallpaper NOOR applies (the honest way to show it on the lock screen). */
    val lockReminderOverlay: Boolean = true,
    /** Draw the same reminder, date and prayer times on the home screen wallpaper as well. */
    val homeOverlay: Boolean = false,
    /** Frosted-glass cards on the lock screen. */
    val lockGlass: Boolean = true,
    /** A Name of Allah in a medallion above the lock-screen reminder (on designs without their own arch). */
    val lockNameCrown: Boolean = true,
    /** Language of the lock-screen / widget prayer + Hijri text (AUTO = follow the translation language). */
    val lockTextLanguage: LockTextLanguage = LockTextLanguage.AUTO,
    /** Fonts + size for reminder text (lock screen, previews, in-app cards). */
    val quoteFonts: app.noor.ui.theme.QuoteFontPrefs = app.noor.ui.theme.QuoteFontPrefs(),
    /** With "each unlock" rotation: show a new reminder every N unlocks (1 = every unlock). */
    val unlocksPerChange: Int = DEFAULT_UNLOCKS_PER_CHANGE,
)

const val DEFAULT_UNLOCKS_PER_CHANGE = 10
val UNLOCKS_PER_CHANGE_OPTIONS = listOf(1, 3, 5, 10, 20)

/** Script for NOOR's lock-screen labels: prayer names, Hijri month, "left", AM/PM. */
enum class LockTextLanguage(val code: String?) {
    AUTO(null), ENGLISH("en"), ARABIC("ar"), URDU("ur");

    fun resolve(translation: app.noor.domain.model.ContentLanguage): String = code ?: translation.code
}

/**
 * The Night Clock's clock type. Before there was a choice of three, a switch ("aod_analog") turned
 * the sideways dial on or off; a phone that has only that older switch keeps what it chose.
 */
internal fun nightClockMode(stored: String?, legacyAnalogSideways: Boolean?): NightClockMode =
    NightClockMode.entries.firstOrNull { it.name == stored }
        ?: if (legacyAnalogSideways == false) NightClockMode.DIGITAL else NightClockMode.AUTO

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {

    private val store = context.noorDataStore

    private object K {
        val onboarding = booleanPreferencesKey("onboarding_complete")
        val language = stringPreferencesKey("app_language")
        val theme = stringPreferencesKey("theme_mode")
        val reducedMotion = booleanPreferencesKey("reduced_motion")
        val seededVersion = intPreferencesKey("seeded_content_version")
        // content
        val contentFilter = stringPreferencesKey("content_filter")
        val translationLang = stringPreferencesKey("selected_translation_language")
        val showArabic = booleanPreferencesKey("show_arabic")
        val trigger = stringPreferencesKey("quote_rotation_trigger")
        val interval = stringPreferencesKey("quote_rotation_interval")
        val avoidRecent = intPreferencesKey("avoid_recent_count")
        val favouritesOnly = booleanPreferencesKey("favourites_only")
        val excludedCategories = stringSetPreferencesKey("excluded_categories")
        val maxLength = stringPreferencesKey("reminder_max_length")
        // clock
        val clockStyle = stringPreferencesKey("clock_style")
        val clock24 = stringPreferencesKey("clock_24_hour") // "system" | "true" | "false"
        val clockNumerals = stringPreferencesKey("clock_numerals")
        val clockFont = stringPreferencesKey("clock_font")
        val clockSize = floatPreferencesKey("clock_size")
        val clockWeight = intPreferencesKey("clock_weight")
        val clockColor = intPreferencesKey("clock_color")
        val clockAlign = stringPreferencesKey("clock_alignment")
        val clockPosition = stringPreferencesKey("clock_position")
        val showDate = booleanPreferencesKey("show_date")
        val showWeekday = booleanPreferencesKey("show_weekday")
        val showHijri = booleanPreferencesKey("show_hijri_date")
        val showSeconds = booleanPreferencesKey("show_seconds")
        val hijriOffset = intPreferencesKey("hijri_offset_days")
        /** True once the user has moved the adjustment: from then on it is theirs, also when it is 0. */
        val hijriOffsetSet = booleanPreferencesKey("hijri_offset_set")
        val hijriCalendar = stringPreferencesKey("hijri_calendar")
        // prayer
        val method = stringPreferencesKey("calculation_method")
        val methodChosen = booleanPreferencesKey("calculation_method_chosen")
        val asrSchool = stringPreferencesKey("asr_school")
        val highLat = stringPreferencesKey("high_latitude_rule")
        val notifEnabled = booleanPreferencesKey("prayer_notifications")
        val notifPrayers = stringSetPreferencesKey("prayer_notification_set")
        val streakReminder = booleanPreferencesKey("prayer_streak_reminder")
        val ramadanMode = stringPreferencesKey("ramadan_mode")
        // location (rounded)
        val locMode = stringPreferencesKey("location_mode")
        val locLat = doublePreferencesKey("location_lat_rounded")
        val locLng = doublePreferencesKey("location_lng_rounded")
        val locLabel = stringPreferencesKey("location_label")
        val locTz = stringPreferencesKey("location_timezone")
        val locAt = longPreferencesKey("location_captured_at")
        // preview / aod
        val pvClock = booleanPreferencesKey("preview_clock")
        val pvReminder = booleanPreferencesKey("preview_reminder")
        val pvPrayer = booleanPreferencesKey("preview_prayer")
        val pvSafe = booleanPreferencesKey("preview_safe_area")
        val pvWallpaper = stringPreferencesKey("preview_wallpaper_id")
        val aodAmoled = booleanPreferencesKey("aod_amoled")
        val aodMinimal = booleanPreferencesKey("aod_minimal")
        val aodReminder = booleanPreferencesKey("aod_reminder")
        val aodPrayer = booleanPreferencesKey("aod_prayer")
        val aodNames = booleanPreferencesKey("aod_names")
        val aodAnalog = booleanPreferencesKey("aod_analog")
        val aodSeconds = booleanPreferencesKey("aod_seconds_hand")
        val aodDate = booleanPreferencesKey("aod_date")
        val aodDreamBright = booleanPreferencesKey("aod_dream_bright")
        val aodBattery = booleanPreferencesKey("aod_show_battery")
        val aodMode = stringPreferencesKey("aod_clock_mode")
        val aodDigital = stringPreferencesKey("aod_digital_style")
        val aodDial = stringPreferencesKey("aod_dial_style")
        val aodColor = stringPreferencesKey("aod_color")
        val aodSize = stringPreferencesKey("aod_size")
        val lockOverlay = booleanPreferencesKey("lock_reminder_overlay")
        val lockOverlayDate = stringPreferencesKey("lock_overlay_rendered_date")
        val homeOverlay = booleanPreferencesKey("home_overlay")
        val liveWanted = booleanPreferencesKey("live_wanted")
        val liveLockIdBefore = intPreferencesKey("live_lock_id_before")
        val noorLockId = intPreferencesKey("noor_lock_id")
        val lockGlass = booleanPreferencesKey("lock_glass")
        val lockNameCrown = booleanPreferencesKey("lock_name_crown")
        val lockTextLang = stringPreferencesKey("lock_text_language")
        val fontArabic = stringPreferencesKey("quote_font_arabic")
        val fontUrdu = stringPreferencesKey("quote_font_urdu")
        val fontEnglish = stringPreferencesKey("quote_font_english")
        val fontSize = stringPreferencesKey("quote_font_size")
        val unlocksPerChange = androidx.datastore.preferences.core.intPreferencesKey("unlocks_per_change")
        val unlockCount = androidx.datastore.preferences.core.intPreferencesKey("unlock_count")
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, default: T): T =
        this[key]?.let { v -> enumValues<T>().firstOrNull { it.name == v } } ?: default

    val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p -> p.toSettings() }
        .distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        val location = if (this[K.locLat] != null && this[K.locLng] != null && this[K.locTz] != null) {
            LocationSnapshot(
                latitude = this[K.locLat]!!,
                longitude = this[K.locLng]!!,
                label = this[K.locLabel] ?: "",
                timezoneId = this[K.locTz]!!,
                mode = enum(K.locMode, LocationMode.MANUAL_COORDINATES),
                capturedAt = this[K.locAt] ?: 0L,
            )
        } else null
        return AppSettings(
            onboardingComplete = this[K.onboarding] ?: false,
            language = enum(K.language, d.language),
            themeMode = enum(K.theme, d.themeMode),
            reducedMotion = this[K.reducedMotion] ?: false,
            content = ContentSelectionPreferences(
                filter = enum(K.contentFilter, ContentFilter.COMBINED),
                translationLanguage = enum(K.translationLang, ContentLanguage.ENGLISH),
                showArabic = this[K.showArabic] ?: true,
                trigger = enum(K.trigger, RotationTrigger.EVERY_UNLOCK),
                fallbackInterval = enum(K.interval, RotationInterval.HOURS_3),
                avoidRecentCount = this[K.avoidRecent] ?: 50,
                favouritesOnly = this[K.favouritesOnly] ?: false,
                excludedCategoryIds = this[K.excludedCategories] ?: emptySet(),
                maxLength = enum(K.maxLength, app.noor.domain.model.ReminderLength.SHORT),
            ),
            clock = ClockPreferences(
                style = enum(K.clockStyle, d.clock.style),
                use24Hour = when (this[K.clock24]) { "true" -> true; "false" -> false; else -> null },
                numerals = enum(K.clockNumerals, d.clock.numerals),
                font = enum(K.clockFont, d.clock.font),
                sizeScale = this[K.clockSize] ?: d.clock.sizeScale,
                weight = this[K.clockWeight] ?: d.clock.weight,
                colorIndex = this[K.clockColor] ?: d.clock.colorIndex,
                alignment = enum(K.clockAlign, d.clock.alignment),
                position = enum(K.clockPosition, d.clock.position),
                showDate = this[K.showDate] ?: d.clock.showDate,
                showWeekday = this[K.showWeekday] ?: d.clock.showWeekday,
                showHijriDate = this[K.showHijri] ?: d.clock.showHijriDate,
                showSeconds = this[K.showSeconds] ?: d.clock.showSeconds,
                // A stored 0 the user never chose is the old default, not a choice: the regional default stands in.
                hijriOffsetDays = if (this[K.hijriOffsetSet] == true) this[K.hijriOffset] ?: 0 else this[K.hijriOffset]?.takeIf { it != 0 } ?: regionalHijriOffset(location),
                hijriCalendar = enum(K.hijriCalendar, app.noor.domain.hijri.HijriCalendar.UMM_AL_QURA),
            ),
            prayer = PrayerSettings(
                method = enum(K.method, d.prayer.method),
                asrSchool = enum(K.asrSchool, d.prayer.asrSchool),
                highLatitudeRule = enum(K.highLat, d.prayer.highLatitudeRule),
                methodChosenByUser = this[K.methodChosen] ?: false,
                notificationsEnabled = this[K.notifEnabled] ?: false,
                notifyPrayers = this[K.notifPrayers]?.mapNotNull { n -> PrayerName.entries.firstOrNull { it.name == n } }?.toSet()
                    ?: d.prayer.notifyPrayers,
                streakReminder = this[K.streakReminder] ?: d.prayer.streakReminder,
                ramadanMode = enum(K.ramadanMode, d.prayer.ramadanMode),
            ),
            location = location,
            preview = PreviewElements(
                showClock = this[K.pvClock] ?: true,
                showReminder = this[K.pvReminder] ?: true,
                showPrayer = this[K.pvPrayer] ?: true,
                showSafeArea = this[K.pvSafe] ?: false,
            ),
            aod = AodPreferences(
                amoledBlack = this[K.aodAmoled] ?: true,
                // "aod_minimal" (hide the Hijri date) is the older form of this switch.
                showHijri = this[K.aodMinimal]?.not() ?: false,
                showDate = this[K.aodDate] ?: true,
                showReminder = this[K.aodReminder] ?: true,
                showNextPrayer = this[K.aodPrayer] ?: true,
                showNames = this[K.aodNames] ?: true,
                mode = nightClockMode(this[K.aodMode], this[K.aodAnalog]),
                digitalStyle = enum(K.aodDigital, NightDigitalStyle.THIN),
                dialStyle = enum(K.aodDial, NightDialStyle.ISLAMIC),
                color = enum(K.aodColor, NightColor.GOLD),
                size = enum(K.aodSize, NightClockSize.MEDIUM),
                secondsHand = this[K.aodSeconds] ?: true,
                dreamBright = this[K.aodDreamBright] ?: true,
                showBattery = this[K.aodBattery] ?: true,
            ),
            previewWallpaperId = this[K.pvWallpaper],
            lockReminderOverlay = this[K.lockOverlay] ?: true,
            homeOverlay = this[K.homeOverlay] ?: false,
            lockGlass = this[K.lockGlass] ?: true,
            lockNameCrown = this[K.lockNameCrown] ?: true,
            lockTextLanguage = enum(K.lockTextLang, LockTextLanguage.AUTO),
            unlocksPerChange = (this[K.unlocksPerChange] ?: DEFAULT_UNLOCKS_PER_CHANGE).coerceIn(1, 100),
            quoteFonts = app.noor.ui.theme.QuoteFontPrefs().let { d ->
                app.noor.ui.theme.QuoteFontPrefs(
                    arabic = enum(K.fontArabic, d.arabic).takeIf { it.script == app.noor.ui.theme.FontScript.ARABIC } ?: d.arabic,
                    urdu = enum(K.fontUrdu, d.urdu).takeIf { it.script == app.noor.ui.theme.FontScript.URDU } ?: d.urdu,
                    english = enum(K.fontEnglish, d.english).takeIf { it.script == app.noor.ui.theme.FontScript.ENGLISH } ?: d.english,
                    size = enum(K.fontSize, d.size),
                )
            },
        )
    }

    // --- writers -----------------------------------------------------------------------

    suspend fun seededContentVersion(): Int = store.data.first()[K.seededVersion] ?: 0
    suspend fun setSeededContentVersion(v: Int) = store.edit { it[K.seededVersion] = v }

    suspend fun setOnboardingComplete(done: Boolean) = store.edit { it[K.onboarding] = done }
    suspend fun setLanguage(l: AppLanguage) = store.edit { it[K.language] = l.name }
    suspend fun setThemeMode(m: ThemeMode) = store.edit { it[K.theme] = m.name }
    suspend fun setReducedMotion(v: Boolean) = store.edit { it[K.reducedMotion] = v }

    suspend fun updateContent(transform: (ContentSelectionPreferences) -> ContentSelectionPreferences) {
        store.edit { p ->
            val c = transform(p.toSettings().content)
            p[K.contentFilter] = c.filter.name
            p[K.translationLang] = c.translationLanguage.name
            p[K.showArabic] = c.showArabic
            p[K.trigger] = c.trigger.name
            p[K.interval] = c.fallbackInterval.name
            p[K.avoidRecent] = c.avoidRecentCount
            p[K.favouritesOnly] = c.favouritesOnly
            p[K.excludedCategories] = c.excludedCategoryIds
            p[K.maxLength] = c.maxLength.name
        }
    }

    suspend fun updateClock(transform: (ClockPreferences) -> ClockPreferences) {
        store.edit { p ->
            val c = transform(p.toSettings().clock)
            p[K.clockStyle] = c.style.name
            p[K.clock24] = c.use24Hour?.toString() ?: "system"
            p[K.clockNumerals] = c.numerals.name
            p[K.clockFont] = c.font.name
            p[K.clockSize] = c.sizeScale
            p[K.clockWeight] = c.weight
            p[K.clockColor] = c.colorIndex
            p[K.clockAlign] = c.alignment.name
            p[K.clockPosition] = c.position.name
            p[K.showDate] = c.showDate
            p[K.showWeekday] = c.showWeekday
            p[K.showHijri] = c.showHijriDate
            p[K.showSeconds] = c.showSeconds
            if (c.hijriOffsetDays != p.toSettings().clock.hijriOffsetDays) p[K.hijriOffsetSet] = true
            p[K.hijriOffset] = c.hijriOffsetDays.coerceIn(-2, 2)
            p[K.hijriCalendar] = c.hijriCalendar.name
        }
    }

    suspend fun updatePrayer(transform: (PrayerSettings) -> PrayerSettings) {
        store.edit { p ->
            val c = transform(p.toSettings().prayer)
            p[K.method] = c.method.name
            p[K.asrSchool] = c.asrSchool.name
            p[K.highLat] = c.highLatitudeRule.name
            p[K.methodChosen] = c.methodChosenByUser
            p[K.notifEnabled] = c.notificationsEnabled
            p[K.notifPrayers] = c.notifyPrayers.map { it.name }.toSet()
            p[K.streakReminder] = c.streakReminder
            p[K.ramadanMode] = c.ramadanMode.name
        }
    }

    suspend fun setLocation(s: LocationSnapshot) = store.edit { p ->
        p[K.locMode] = s.mode.name
        p[K.locLat] = s.latitude
        p[K.locLng] = s.longitude
        p[K.locLabel] = s.label
        p[K.locTz] = s.timezoneId
        p[K.locAt] = s.capturedAt
    }

    suspend fun clearLocation() = store.edit { p ->
        p.remove(K.locMode); p.remove(K.locLat); p.remove(K.locLng); p.remove(K.locLabel); p.remove(K.locTz); p.remove(K.locAt)
    }

    suspend fun updatePreview(transform: (PreviewElements) -> PreviewElements) = store.edit { p ->
        val c = transform(p.toSettings().preview)
        p[K.pvClock] = c.showClock; p[K.pvReminder] = c.showReminder; p[K.pvPrayer] = c.showPrayer; p[K.pvSafe] = c.showSafeArea
    }

    /** Local date the lock wallpaper overlay was last rendered for (drives the after-midnight Hijri refresh). */
    suspend fun lockOverlayRenderedDate(): String? = store.data.first()[K.lockOverlayDate]
    suspend fun setLockOverlayRenderedDate(d: String) = store.edit { it[K.lockOverlayDate] = d }

    suspend fun setLockGlass(v: Boolean) = store.edit { it[K.lockGlass] = v }
    suspend fun setLockNameCrown(v: Boolean) = store.edit { it[K.lockNameCrown] = v }
    suspend fun setLockTextLanguage(v: LockTextLanguage) = store.edit { it[K.lockTextLang] = v.name }

    suspend fun setUnlocksPerChange(n: Int) = store.edit { it[K.unlocksPerChange] = n.coerceIn(1, 100); it[K.unlockCount] = 0 }

    /** Unlocks counted since the reminder last changed (drives "next change in N unlocks"). */
    val unlockCount: Flow<Int> = store.data.map { it[K.unlockCount] ?: 0 }

    /**
     * Counts one unlock atomically. Returns true when this unlock reaches [perChange] — then the
     * counter resets and the caller shows a new reminder.
     */
    suspend fun countUnlock(perChange: Int): Boolean {
        var due = false
        store.edit { p ->
            val n = (p[K.unlockCount] ?: 0) + 1
            due = n >= perChange
            p[K.unlockCount] = if (due) 0 else n
        }
        return due
    }

    suspend fun resetUnlockCount() = store.edit { it[K.unlockCount] = 0 }
    suspend fun setQuoteFonts(v: app.noor.ui.theme.QuoteFontPrefs) = store.edit {
        it[K.fontArabic] = v.arabic.name; it[K.fontUrdu] = v.urdu.name; it[K.fontEnglish] = v.english.name; it[K.fontSize] = v.size.name
    }

    suspend fun setLockReminderOverlay(v: Boolean) = store.edit { it[K.lockOverlay] = v }
    suspend fun setHomeOverlay(v: Boolean) = store.edit { it[K.homeOverlay] = v }

    /** The user chose the Live lock screen: NOOR must not put a still picture over it. */
    suspend fun liveWanted(): Boolean = store.data.first()[K.liveWanted] ?: false
    suspend fun setLiveWanted(v: Boolean) = store.edit { it[K.liveWanted] = v }
    /** Android's id of the lock wallpaper NOOR had set when Live was chosen, and of the last one NOOR set; -1 for none. */
    suspend fun liveLockIdBefore(): Int = store.data.first()[K.liveLockIdBefore] ?: -1
    suspend fun setLiveLockIdBefore(v: Int) = store.edit { it[K.liveLockIdBefore] = v }
    suspend fun noorLockId(): Int = store.data.first()[K.noorLockId] ?: -1
    suspend fun setNoorLockId(v: Int) = store.edit { it[K.noorLockId] = v }

    suspend fun setPreviewWallpaper(id: String) = store.edit { it[K.pvWallpaper] = id }

    suspend fun updateAod(transform: (AodPreferences) -> AodPreferences) = store.edit { p ->
        val c = transform(p.toSettings().aod)
        p[K.aodAmoled] = c.amoledBlack; p[K.aodMinimal] = !c.showHijri; p[K.aodDate] = c.showDate; p[K.aodReminder] = c.showReminder; p[K.aodPrayer] = c.showNextPrayer; p[K.aodNames] = c.showNames
        p[K.aodMode] = c.mode.name; p[K.aodDigital] = c.digitalStyle.name; p[K.aodDial] = c.dialStyle.name; p[K.aodColor] = c.color.name; p[K.aodSize] = c.size.name; p[K.aodSeconds] = c.secondsHand
        p[K.aodDreamBright] = c.dreamBright
        p[K.aodBattery] = c.showBattery
    }

    /** Data deletion (FR-009): resets everything except the seeded-content marker. */
    suspend fun resetAll() = store.edit { p ->
        val seeded = p[K.seededVersion]
        p.clear()
        if (seeded != null) p[K.seededVersion] = seeded
    }
}

/**
 * The Hijri adjustment to start from, by where the user is. India, Pakistan, Bangladesh and their
 * neighbours that sight the moon locally begin each month usually a day after Saudi Arabia's
 * calendar, so there the date starts one day back. It is only where the adjustment starts: the user
 * can move it.
 *
 * The place is the saved prayer location. Until one is saved, the phone's time zone stands in.
 */
internal fun regionalHijriOffset(location: LocationSnapshot?, zone: String = java.util.TimeZone.getDefault().id): Int = when {
    location != null -> if (inSouthAsia(location.latitude, location.longitude)) -1 else 0
    zone in setOf("Asia/Kolkata", "Asia/Calcutta", "Asia/Karachi", "Asia/Dhaka", "Asia/Dacca", "Asia/Kathmandu", "Asia/Katmandu", "Asia/Colombo") -> -1
    else -> 0
}

/**
 * Roughly the Indian subcontinent: India, Pakistan, Bangladesh, Nepal, Bhutan and Sri Lanka. Drawn
 * with a few straight edges, so it is right for towns and cities and only approximate at the borders
 * (Afghanistan, Tibet and Myanmar are left out).
 */
internal fun inSouthAsia(lat: Double, lng: Double): Boolean {
    if (lat < 5.8 || lat > 37.1 || lng < 60.9 || lng > 97.5) return false
    // Afghanistan, to the north-west of Pakistan.
    if ((lat > 29.5 && lng < 66.5) || (lat > 31.5 && lng < 69.3)) return false
    // Tibet, north of Nepal, Bhutan and Arunachal Pradesh.
    if (lng > 81.0 && lat > 29.5) return false
    // East of Bangladesh only India's north-east remains; further south is Myanmar.
    if (lng > 92.8 && (lat < 22.0 || lat > 29.5)) return false
    return true
}
