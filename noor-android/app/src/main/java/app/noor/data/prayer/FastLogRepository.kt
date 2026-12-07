package app.noor.data.prayer

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.fastLogStore: DataStore<Preferences> by preferencesDataStore(name = FastLogRepository.STORE)

/**
 * The days the user ticked as fasted: a private list, like the prayer tracker's. NOOR never uploads
 * it. Its file is part of the phone's own Google backup (res/xml/data_extraction_rules.xml).
 */
@Singleton
class FastLogRepository @Inject constructor(@ApplicationContext context: Context) {
    private val store = context.fastLogStore
    private val key = stringSetPreferencesKey("fasted")

    val fasted: Flow<Set<LocalDate>> = store.data.map { p ->
        p[key].orEmpty().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
    }

    /** Ticks or unticks [date]; returns true when it is now ticked. */
    suspend fun toggle(date: LocalDate): Boolean {
        var on = false
        store.edit { p ->
            val set = p[key].orEmpty().toMutableSet()
            on = set.add(date.toString())
            if (!on) set.remove(date.toString())
            // A little over three years: several Ramadans, and no more.
            val oldest = date.minusDays(KEEP_DAYS).toString()
            set.removeAll { it < oldest }
            if (set.isEmpty()) p.remove(key) else p[key] = set
        }
        return on
    }

    /** Erases the whole list ("Delete all data"). */
    suspend fun clear() {
        store.edit { it.clear() }
    }

    companion object {
        /** The DataStore's name; its file is datastore/<name>.preferences_pb, which the backup rules name. */
        const val STORE = "noor_fast_log"
        private const val KEEP_DAYS = 1200L
    }
}
