package app.noor.widget

import android.content.Context
import app.noor.domain.dhikr.Tasbih
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** [phrase] indexes [Tasbih.cycle]; [today] is every tap made today. */
data class TasbihState(val phrase: Int = 0, val count: Int = 0, val today: Int = 0, val day: String = "")

/**
 * The tasbih widget's counter. Kept in a small preferences file and mirrored in a StateFlow, so a
 * widget that is already on screen redraws at once on each tap.
 */
object TasbihStore {
    private const val FILE = "noor_tasbih"
    private val flow = MutableStateFlow(TasbihState())
    private var loaded = false

    fun state(context: Context): StateFlow<TasbihState> { current(context); return flow }

    @Synchronized
    fun current(context: Context): TasbihState {
        if (!loaded) {
            val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            flow.value = TasbihState(p.getInt("phrase", 0).coerceIn(0, Tasbih.cycle.lastIndex), p.getInt("count", 0), p.getInt("today", 0), p.getString("day", "").orEmpty())
            loaded = true
        }
        // A new day starts today's total again; the phrase and count carry on.
        val day = LocalDate.now().toString()
        if (flow.value.day != day) save(context, flow.value.copy(today = 0, day = day))
        return flow.value
    }

    @Synchronized
    fun tap(context: Context): TasbihState {
        val s = current(context)
        val (phrase, count) = Tasbih.next(s.phrase, s.count)
        return save(context, s.copy(phrase = phrase, count = count, today = s.today + 1))
    }

    /** Back to the first phrase at zero. Today's total stays. */
    @Synchronized
    fun reset(context: Context): TasbihState = save(context, current(context).copy(phrase = 0, count = 0))

    private fun save(context: Context, s: TasbihState): TasbihState {
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("phrase", s.phrase).putInt("count", s.count).putInt("today", s.today).putString("day", s.day).apply()
        flow.value = s
        return s
    }
}
