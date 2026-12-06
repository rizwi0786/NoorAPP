package app.noor.feature.settings

import android.content.Context
import androidx.annotation.StringRes
import app.noor.R
import app.noor.ui.navigation.Routes

/**
 * Every option in NOOR and the screen it lives on, so "Search settings" can answer "where was that?".
 * Titles and screen names are the same (translated) strings the screens show; [keywords] add common
 * English words people search with ("font", "seconds", "dark"…).
 */
data class SettingEntry(
    @StringRes val title: Int,
    /** Name of the screen the option is on. */
    @StringRes val where: Int,
    /** Navigation route; [Routes.SETTINGS] means a section of the Settings tab itself ([anchor]). */
    val route: String,
    val keywords: String = "",
    @StringRes val description: Int? = null,
    val anchor: String? = null,
)

object SettingsIndex {
    private const val HUB = Routes.SETTINGS

    val entries: List<SettingEntry> = listOf(
        // Settings tab
        SettingEntry(R.string.settings_language, R.string.settings_title, HUB, "language app urdu arabic english", anchor = HubSection.APPEARANCE),
        SettingEntry(R.string.settings_theme, R.string.settings_title, HUB, "theme dark light night mode colour color", anchor = HubSection.APPEARANCE),
        SettingEntry(R.string.settings_reduced_motion, R.string.settings_title, HUB, "animation motion", anchor = HubSection.APPEARANCE),
        SettingEntry(R.string.settings_translation, R.string.settings_title, HUB, "translation language urdu english reminder", anchor = HubSection.REMINDERS),
        SettingEntry(R.string.settings_show_arabic, R.string.settings_title, HUB, "arabic text quran", R.string.settings_show_arabic_desc, anchor = HubSection.REMINDERS),
        SettingEntry(R.string.report_issue, R.string.settings_title, HUB, "report mistake error problem", R.string.report_issue_desc, anchor = HubSection.REMINDERS),
        SettingEntry(R.string.lock_overlay, R.string.settings_title, HUB, "lock screen reminder verse hadith overlay", R.string.lock_overlay_desc, anchor = HubSection.LOCK),
        SettingEntry(R.string.settings_clear_cache, R.string.settings_title, HUB, "cache storage space", anchor = HubSection.PRIVACY),
        SettingEntry(R.string.settings_delete_data, R.string.settings_title, HUB, "delete reset erase privacy", anchor = HubSection.PRIVACY),
        SettingEntry(R.string.settings_onboarding_again, R.string.settings_title, HUB, "welcome setup start again tutorial", anchor = HubSection.ABOUT),
        SettingEntry(R.string.about_title, R.string.settings_title, Routes.ABOUT, "about sources licence license version"),
        SettingEntry(R.string.diagnostics_title, R.string.settings_title, Routes.DIAGNOSTICS, "diagnostics battery problem not working"),

        // Reminder & wallpaper changes
        SettingEntry(R.string.rotation_trigger, R.string.rotation_title, Routes.ROTATION, "change reminder when unlock interval timer hours rotation"),
        SettingEntry(R.string.unlock_change_after, R.string.rotation_title, Routes.ROTATION, "unlock count every times"),
        SettingEntry(R.string.rotation_source, R.string.rotation_title, Routes.ROTATION, "quran hadith source"),
        SettingEntry(R.string.rotation_length, R.string.rotation_title, Routes.ROTATION, "short long length"),
        SettingEntry(R.string.rotation_avoid_recent, R.string.rotation_title, Routes.ROTATION, "repeat repetition recent"),
        SettingEntry(R.string.rotation_favourites_only, R.string.rotation_title, Routes.ROTATION, "favourite favorite only", R.string.rotation_favourites_only_desc),
        SettingEntry(R.string.rotation_topics, R.string.rotation_title, Routes.ROTATION, "topics categories subjects"),
        SettingEntry(R.string.wp_rotation, R.string.rotation_title, Routes.ROTATION, "wallpaper background auto automatic change shuffle random rotation with reminder", R.string.wp_rotation_summary),

        // Wallpapers
        SettingEntry(R.string.nav_wallpapers, R.string.nav_wallpapers, Routes.WALLPAPERS, "wallpaper background pattern photo picture image favourite apply", R.string.wallpapers_summary),

        // Clock
        SettingEntry(R.string.clock_style, R.string.qa_clock, Routes.CLOCK, "clock analog digital stacked minimal dial hands watch"),
        SettingEntry(R.string.clock_show_seconds, R.string.qa_clock, Routes.CLOCK, "seconds hand sweep clock", R.string.clock_seconds_desc),
        SettingEntry(R.string.clock_format, R.string.qa_clock, Routes.CLOCK, "24 hour 12 hour am pm format time"),
        SettingEntry(R.string.clock_numerals, R.string.qa_clock, Routes.CLOCK, "numbers digits arabic numerals"),
        SettingEntry(R.string.clock_font, R.string.qa_clock, Routes.CLOCK, "clock font typeface"),
        SettingEntry(R.string.clock_size, R.string.qa_clock, Routes.CLOCK, "clock size big small"),
        SettingEntry(R.string.clock_weight, R.string.qa_clock, Routes.CLOCK, "bold thin weight"),
        SettingEntry(R.string.clock_color, R.string.qa_clock, Routes.CLOCK, "clock colour color gold"),
        SettingEntry(R.string.clock_alignment, R.string.qa_clock, Routes.CLOCK, "left right centre center alignment"),
        SettingEntry(R.string.clock_position, R.string.qa_clock, Routes.CLOCK, "position top middle place"),
        SettingEntry(R.string.clock_show_date, R.string.qa_clock, Routes.CLOCK, "date"),
        SettingEntry(R.string.clock_show_weekday, R.string.qa_clock, Routes.CLOCK, "day weekday"),
        SettingEntry(R.string.clock_show_hijri, R.string.qa_clock, Routes.CLOCK, "hijri islamic date"),
        SettingEntry(R.string.hijri_cal_title, R.string.qa_clock, Routes.CLOCK, "hijri calendar umm al qura"),
        SettingEntry(R.string.hijri_adjust_title, R.string.qa_clock, Routes.CLOCK, "hijri date correction moon sighting adjust day"),

        // Lock-screen preview
        SettingEntry(R.string.quote_fonts, R.string.qa_preview, Routes.PREVIEW, "font reminder quran urdu nastaliq text style"),
        SettingEntry(R.string.lock_text_language, R.string.qa_preview, Routes.PREVIEW, "lock screen language translation"),
        SettingEntry(R.string.preview_el_reminder, R.string.qa_preview, Routes.PREVIEW, "reminder lock screen show"),
        SettingEntry(R.string.lock_glass, R.string.qa_preview, Routes.PREVIEW, "glass frosted card blur background readable text", R.string.lock_glass_desc),
        SettingEntry(R.string.lock_name_crown, R.string.qa_preview, Routes.PREVIEW, "name of allah asma husna medallion top space lock screen", R.string.lock_name_crown_desc),
        SettingEntry(R.string.preview_el_prayer, R.string.qa_preview, Routes.PREVIEW, "prayer times lock screen"),
        SettingEntry(R.string.preview_wallpaper, R.string.qa_preview, Routes.PREVIEW, "preview wallpaper"),

        // Night clock
        SettingEntry(R.string.nc_ambient_title, R.string.qa_aod, Routes.AOD, "night clock bedside ambient always on"),
        SettingEntry(R.string.nc_dream_title, R.string.qa_aod, Routes.AOD, "screen saver charging dream"),
        SettingEntry(R.string.nc_face_title, R.string.qa_aod, Routes.AOD, "night clock face style analog digital auto sideways landscape upright", R.string.nc_mode_auto_desc),
        SettingEntry(R.string.nc_digital_style, R.string.qa_aod, Routes.AOD, "night clock digital thin bold elegant serif stacked outline font"),
        SettingEntry(R.string.nc_dial_style, R.string.qa_aod, Routes.AOD, "night clock analog dial islamic calligraphy star khatam numbers minimal hands"),
        SettingEntry(R.string.nc_color, R.string.qa_aod, Routes.AOD, "night clock colour color gold white emerald green blue rose pink red", R.string.nc_color_red_desc),
        SettingEntry(R.string.nc_size, R.string.qa_aod, Routes.AOD, "night clock size small medium large big"),
        SettingEntry(R.string.nc_seconds, R.string.qa_aod, Routes.AOD, "seconds hand sweep night clock", R.string.nc_seconds_desc),
        SettingEntry(R.string.aod_amoled, R.string.qa_aod, Routes.AOD, "black amoled battery dark", R.string.aod_amoled_desc),
        SettingEntry(R.string.nc_date, R.string.qa_aod, Routes.AOD, "night clock date weekday day"),
        SettingEntry(R.string.clock_show_hijri, R.string.qa_aod, Routes.AOD, "night clock hijri islamic date"),
        SettingEntry(R.string.aod_reminder, R.string.qa_aod, Routes.AOD, "reminder night"),
        SettingEntry(R.string.aod_prayer, R.string.qa_aod, Routes.AOD, "next prayer night"),
        SettingEntry(R.string.names_title, R.string.qa_aod, Routes.AOD, "99 names asma ul husna allah", R.string.nc_names_desc),

        // Prayer
        SettingEntry(R.string.section_location, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "location city gps place"),
        SettingEntry(R.string.section_method, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "calculation method karachi"),
        SettingEntry(R.string.section_asr, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "asr hanafi shafi juristic"),
        SettingEntry(R.string.section_high_latitude, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "high latitude"),
        SettingEntry(R.string.section_adjustments, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "adjust minutes correction prayer time"),
        SettingEntry(R.string.section_reminders, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "prayer alert notification adhan azan sound streak reminder prayed backup google restore"),
        SettingEntry(R.string.notif_enable, R.string.prayer_settings, Routes.PRAYER_SETTINGS, "notification alert", R.string.notif_enable_desc),

        // Other places
        SettingEntry(R.string.mosques_title, R.string.mosques_title, Routes.MOSQUES, "mosque masjid dargah nearby map directions"),
        SettingEntry(R.string.widgets_title, R.string.widgets_title, Routes.WIDGETS, "widget home screen tasbih counter dhikr tracker streak prayer hijri name", R.string.widgets_summary),
        SettingEntry(R.string.names_title, R.string.names_title, Routes.NAMES, "99 names allah asma"),
    )

    /** Every word typed must appear in the title, description, screen name or keywords (case-insensitive). */
    fun search(context: Context, query: String): List<SettingEntry> {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return entries.filter { e ->
            val text = buildString {
                append(context.getString(e.title)).append(' ')
                e.description?.let { append(context.getString(it)).append(' ') }
                append(context.getString(e.where)).append(' ')
                append(e.keywords)
            }.lowercase()
            words.all { it in text }
        }.distinctBy { it.title to it.route }
    }
}

/** Sections of the Settings tab that search results can scroll to. */
object HubSection {
    const val APPEARANCE = "appearance"
    const val LOCK = "lock"
    const val REMINDERS = "reminders"
    const val WALLPAPERS = "wallpapers"
    const val PRAYER = "prayer"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"
}
