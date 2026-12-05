package app.noor.data.prayer

import android.content.Context
import androidx.datastore.core.DataStore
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

private val Context.prayerLogStore: DataStore<Preferences> by preferencesDataStore(name = "noor_prayer_log")

/**
 * Which prayers the user ticked as prayed, by day. Kept on the device only (never uploaded): it is
 * a private aid to regularity, shown by the tracker widget and the Prayer screen.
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
            val key = stringSetPreferencesKey(date.toString())
            val set = p[key].orEmpty().toMutableSet()
            on = set.add(prayer.name)
            if (!on) set.remove(prayer.name)
            if (set.isEmpty()) p.remove(key) else p[key] = set
            // Keep a little over a year: enough for any streak the screen shows.
            val oldest = date.minusDays(KEEP_DAYS).toString()
            p.asMap().keys.filter { it.name < oldest }.forEach { p.remove(it) }
        }
        return on
    }

    private fun Preferences.toLog(): Map<LocalDate, Set<PrayerName>> = asMap().mapNotNull { (k, v) ->
        val date = runCatching { LocalDate.parse(k.name) }.getOrNull() ?: return@mapNotNull null
        val names = (v as? Set<*>)?.mapNotNull { n -> PrayerName.entries.firstOrNull { it.name == n } }?.toSet().orEmpty()
        date to names
    }.toMap()

    private companion object {
        const val KEEP_DAYS = 400L
    }
}
