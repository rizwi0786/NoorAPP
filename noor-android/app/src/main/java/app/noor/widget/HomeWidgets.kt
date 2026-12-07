package app.noor.widget

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.absolutePadding
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import app.noor.MainActivity
import app.noor.R
import app.noor.domain.model.CurrentPrayer
import app.noor.domain.model.PrayerName
import app.noor.domain.prayer.PrayerStreak
import app.noor.ui.navigation.DeepLinks
import app.noor.ui.navigation.Routes
import app.noor.ui.util.label
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime
import kotlin.math.min
import kotlin.math.sqrt

/**
 * NOOR's home-screen widgets. Each one is a picture drawn by [WidgetArt] with see-through tap zones
 * over it and, where a prayer is counting down, a live Chronometer placed at the spot the picture
 * leaves for it.
 */
abstract class NoorWidget internal constructor(private val kind: WidgetKind) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext
        val loadedAt = WidgetRefresh.version.value
        val first = WidgetData.load(app)
        val fonts = WidgetArt.Fonts(app)
        provideContent {
            // This block lives as long as the widget's session, so it reloads when told to.
            val version by WidgetRefresh.version.collectAsState()
            var data by remember { mutableStateOf(first) }
            LaunchedEffect(version) { if (version != loadedAt) data = WidgetData.load(app) }
            val tasbih = if (kind == WidgetKind.TASBIH) TasbihStore.state(app).collectAsState().value else TasbihState()
            WidgetContent(app, kind, data, tasbih, fonts)
        }
    }
}

class VerseWidget : NoorWidget(WidgetKind.REMINDER)
class TransparentVerseWidget : NoorWidget(WidgetKind.REMINDER_PLAIN)
class NextPrayerWidget : NoorWidget(WidgetKind.PRAYER)
class PrayerTimesWidget : NoorWidget(WidgetKind.TRACKER)
class HijriDateWidget : NoorWidget(WidgetKind.HIJRI)
class DashboardWidget : NoorWidget(WidgetKind.OVERVIEW)
class NameWidget : NoorWidget(WidgetKind.NAME)
class TasbihWidget : NoorWidget(WidgetKind.TASBIH)
class QiblaWidget : NoorWidget(WidgetKind.QIBLA)

@Composable
internal fun WidgetContent(context: Context, kind: WidgetKind, d: WidgetData, tasbih: TasbihState, fonts: WidgetArt.Fonts) {
    val size = LocalSize.current
    val w = size.width.value.coerceAtLeast(40f)
    val h = size.height.value.coerceAtLeast(40f)
    val art = remember(kind, d, tasbih, w, h) { d.draw(kind, w, h, bitmapScale(context, w, h), fonts, tasbih) }
    val reminder = d.content?.let { Routes.reminder(it.id) } ?: Routes.REMINDERS

    // A tap anywhere that is not a zone of its own.
    val whole: Action = when (kind) {
        WidgetKind.REMINDER, WidgetKind.REMINDER_PLAIN, WidgetKind.OVERVIEW -> open(context, reminder)
        WidgetKind.PRAYER, WidgetKind.TRACKER -> open(context, Routes.PRAYER)
        WidgetKind.HIJRI -> open(context, Routes.HOME)
        WidgetKind.NAME -> open(context, Routes.NAMES)
        WidgetKind.QIBLA -> open(context, Routes.QIBLA)
        WidgetKind.TASBIH -> actionRunCallback<TasbihTapAction>()
    }
    var frame = GlanceModifier.fillMaxSize()
    if (kind != WidgetKind.REMINDER_PLAIN) frame = frame.appWidgetBackground().cornerRadius(d.radius.dp)

    Box(frame.clickable(whole)) {
        Image(ImageProvider(art.bitmap), d.describe(kind, tasbih), GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        val current = d.current
        val chrono = art.chrono
        if (chrono != null && current != null) Countdown(context, d, chrono, current)
        art.zones.forEach { zone ->
            zoneAction(context, d, zone.id)?.let { (action, label) ->
                Box(
                    GlanceModifier.fillMaxSize().absolutePadding(
                        left = zone.left.coerceAtLeast(0f).dp, top = zone.top.coerceAtLeast(0f).dp,
                        right = (w - zone.right).coerceAtLeast(0f).dp, bottom = (h - zone.bottom).coerceAtLeast(0f).dp,
                    ),
                ) {
                    Box(GlanceModifier.fillMaxSize().semantics { contentDescription = label }.clickable(action)) {}
                }
            }
        }
    }
}

/** What tapping the zone [id] does, and how a screen reader names it; null leaves it to the whole widget. */
private fun zoneAction(context: Context, d: WidgetData, id: String): Pair<Action, String>? = when {
    id == WidgetArt.ZONE_FAVOURITE ->
        actionRunCallback<FavouriteAction>() to d.ctx.getString(if (d.favourite) R.string.cd_unfavourite else R.string.cd_favourite)
    id == WidgetArt.ZONE_NEXT -> actionRunCallback<NextReminderAction>() to d.ctx.getString(R.string.cd_next_reminder)
    id == WidgetArt.ZONE_RESET -> actionRunCallback<TasbihResetAction>() to d.ctx.getString(R.string.widget_tasbih_reset)
    id == WidgetArt.ZONE_PRAYER -> open(context, Routes.PRAYER) to d.ctx.getString(R.string.nav_prayer)
    id.startsWith(WidgetArt.ZONE_CELL) -> d.tracker?.let { t ->
        // Only a prayer whose time has begun can be ticked.
        t.times.getOrNull(id.removePrefix(WidgetArt.ZONE_CELL).toIntOrNull() ?: -1)?.takeIf { t.started(it, d.now) }?.let { p ->
            actionRunCallback<TogglePrayerAction>(actionParametersOf(TogglePrayerAction.PRAYER to p.name.name)) to
                d.ctx.getString(if (p.name in t.prayed) R.string.widget_prayed_undo else R.string.widget_mark_prayed, d.ctx.getString(p.name.label()))
        }
    }
    else -> null
}

/** Live countdown via the platform Chronometer: it ticks every second with no widget updates. */
@Composable
private fun Countdown(context: Context, d: WidgetData, at: WidgetArt.Chrono, current: CurrentPrayer) {
    val millis = (current.end.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0)
    val views = RemoteViews(context.packageName, R.layout.widget_chrono).apply {
        setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + millis, d.ctx.getString(if (current.upcoming) R.string.prayer_in else R.string.widget_left), true)
        setChronometerCountDown(R.id.countdown, true)
        setTextViewTextSize(R.id.countdown, TypedValue.COMPLEX_UNIT_DIP, at.size)
        setTextColor(R.id.countdown, at.color)
        setInt(R.id.countdown, "setGravity", at.gravity)
    }
    Box(GlanceModifier.fillMaxSize().absolutePadding(left = at.left.dp, top = at.y.dp, right = at.right.dp)) {
        AndroidRemoteViews(views, GlanceModifier.fillMaxWidth())
    }
}

/** Opens the app on [route]. Each route is its own link, so the launcher keeps them apart. */
private fun open(context: Context, route: String): Action = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .setData(DeepLinks.uri(route))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
)

/**
 * Pixels per dp for the picture: the screen's own sharpness, but never so large that a big widget's
 * pictures pass what one widget update may carry (about one and a half screens of pixels in all,
 * and the launcher asks for a picture per orientation, four on a folding phone).
 */
internal fun bitmapScale(context: Context, w: Float, h: Float): Float {
    val dm = context.resources.displayMetrics
    val budget = dm.widthPixels.toFloat() * dm.heightPixels * 0.3f
    return min(min(dm.density, 3f), sqrt(budget / (w * h))).coerceAtLeast(1f)
}

// ---- What taps do --------------------------------------------------------------------------------

class NextReminderAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.widgetDeps().coordinator().nextNow()
        NoorWidgets.updateAll(context)
    }
}

/** Saves the reminder on show to favourites, or takes it out again. */
class FavouriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val content = context.widgetDeps().content()
        val active = content.observeActiveContent().first() ?: return
        content.setFavourite(active.content.id, !active.isFavourite)
        NoorWidgets.updateAll(context)
    }
}

/** Ticks or unticks one of the tracker's prayers. */
class TogglePrayerAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val name = PrayerName.entries.firstOrNull { it.name == parameters[PRAYER] } ?: return
        val deps = context.widgetDeps()
        val now = ZonedDateTime.now()
        val today = deps.prayers().schedule(now.toLocalDate()) ?: return
        val day = PrayerStreak.day(now, today, deps.prayers().schedule(now.toLocalDate().minusDays(1)), emptyMap())
        val time = day.times.firstOrNull { it.name == name } ?: return
        if (!day.started(time, now)) return
        app.noor.notifications.PrayerTracker.toggle(context, day.date, name)
        NoorWidgets.updateAll(context)
    }

    companion object {
        val PRAYER = ActionParameters.Key<String>("prayer")
    }
}

/** One more on the tasbih. The counter redraws itself; the update only wakes a widget that was asleep. */
class TasbihTapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TasbihStore.tap(context)
        TasbihWidget().updateAll(context)
    }
}

class TasbihResetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TasbihStore.reset(context)
        TasbihWidget().updateAll(context)
    }
}

// ---- Receivers (the names the launcher remembers placed widgets by) --------------------------------

class VerseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = VerseWidget() }
class TransparentVerseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TransparentVerseWidget() }
class NextPrayerWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget() }
class PrayerTimesWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PrayerTimesWidget() }
class HijriDateWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = HijriDateWidget() }
class DashboardWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DashboardWidget() }
class QiblaWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QiblaWidget() }
class TasbihWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TasbihWidget() }

class NameWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NameWidget()

    /** The first Name widget placed: start the hourly wake-up that changes the Name. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        NoorWidgets.updateAllAsync(context)
    }
}
