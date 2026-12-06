package app.noor.data.prayer

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.noor.domain.model.PrayerName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.prayerLogStore: DataStore<Preferences> by preferencesDataStore(name = PrayerLogRepository.STORE)

/**
 * Which prayers the user ticked as prayed, by day: a private aid to regularity, shown by the tracker
 * widget and the Prayer screen. NOOR never uploads it anywhere. Its file is part of the phone's own
 * Google backup (res/xml/data_extraction_rules.xml), so a streak survives a reinstall or a new phone.
 */
@Singleton
class PrayerLogRepository @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.prayerLogStore

    val log: Flow<Map<LocalDate, Set<PrayerName>>> = store.data.map { it.toLog() }

    suspend fun current(): Map<LocalDate, Set<PrayerName>> = log.first()

    /** Ticks or unticks [prayer] on [date]; returns true when it is now ticked. */
    suspend fun toggle(date: LocalDate, prayer: PrayerName): Boolean {
        var on = false
        store.edit { p ->
            p.change(date) { set ->
                on = set.add(prayer.name)
                if (!on) set.remove(prayer.name)
            }
        }
        return on
    }

    /** Ticks [prayer] on [date]; a second time changes nothing (the notification's "Prayed" button). */
    suspend fun mark(date: LocalDate, prayer: PrayerName) {
        store.edit { p -> p.change(date) { it.add(prayer.name) } }
    }

    /** Erases the whole log ("Delete all data"). */
    suspend fun clear() {
        store.edit { it.clear() }
    }

    private fun MutablePreferences.change(date: LocalDate, change: (MutableSet<String>) -> Unit) {
        val key = stringSetPreferencesKey(date.toString())
        val set = this[key].orEmpty().toMutableSet()
        change(set)
        if (set.isEmpty()) remove(key) else this[key] = set
        // Keep a little over a year: enough for any streak the screen shows.
        val oldest = date.minusDays(KEEP_DAYS).toString()
        asMap().keys.filter { it.name < oldest }.forEach { remove(it) }
    }

    private fun Preferences.toLog(): Map<LocalDate, Set<PrayerName>> = asMap().mapNotNull { (k, v) ->
        val date = runCatching { LocalDate.parse(k.name) }.getOrNull() ?: return@mapNotNull null
        val names = (v as? Set<*>)?.mapNotNull { n -> PrayerName.entries.firstOrNull { it.name == n } }?.toSet().orEmpty()
        date to names
    }.toMap()

    companion object {
        /** The DataStore's name; its file is datastore/<name>.preferences_pb, which the backup rules name. */
        const val STORE = "noor_prayer_log"
        private const val KEEP_DAYS = 400L
    }
}
