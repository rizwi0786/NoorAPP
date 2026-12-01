package app.noor.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import app.noor.MainActivity
import app.noor.R
import app.noor.ui.util.iconName
import app.noor.ui.util.shownTime
import app.noor.ui.util.stateRes
import app.noor.ui.util.titleRes
import app.noor.domain.model.PrayerName

// ---- Generic (Material You) design -------------------------------------------------------------
// Follows the phone's wallpaper colours on Android 12+; NOOR emerald/gold palette otherwise.

private val NoorWidgetColors = ColorProviders(
    light = lightColorScheme(
        primary = Color(0xFF17604A), onPrimary = Color.White, primaryContainer = Color(0xFFCDEBDD), onPrimaryContainer = Color(0xFF0B3528),
        secondary = Color(0xFF9C7A2E), surface = Color(0xFFFBF8F1), onSurface = Color(0xFF16201C), surfaceVariant = Color(0xFFEDE4D1),
        onSurfaceVariant = Color(0xFF4C5A54), background = Color(0xFFFBF8F1),
    ),
    dark = darkColorScheme(
        primary = Color(0xFF7FD4B3), onPrimary = Color(0xFF05140F), primaryContainer = Color(0xFF0B3528), onPrimaryContainer = Color(0xFF7FD4B3),
        secondary = Color(0xFFE6C77E), surface = Color(0xFF0E1B18), onSurface = Color(0xFFEDEFEA), surfaceVariant = Color(0xFF13241F),
        onSurfaceVariant = Color(0xFFB7C2BC), background = Color(0xFF0A1412),
    ),
)

@Composable
private fun NoorGlanceTheme(content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) GlanceTheme(content = content)
    else GlanceTheme(colors = NoorWidgetColors, content = content)
}

private fun ts(size: Int, color: ColorProvider, bold: Boolean = false, align: TextAlign = TextAlign.Start) =
    TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align)

@Composable
private fun Card(padding: Int = 14, content: @Composable () -> Unit) {
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().cornerRadius(24.dp)
            .background(GlanceTheme.colors.widgetBackground).padding(padding.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) { content() }
}

private fun prayerIcon(p: PrayerName): Int = when (p) {
    PrayerName.FAJR, PrayerName.SUNRISE, PrayerName.MAGHRIB -> R.drawable.ic_wp_twilight
    PrayerName.DHUHR, PrayerName.ASR -> R.drawable.ic_wp_sun
    PrayerName.ISHA -> R.drawable.ic_wp_moon
}

private fun label(context: Context, p: PrayerName): String = context.getString(
    when (p) {
        PrayerName.FAJR -> R.string.prayer_fajr
        PrayerName.SUNRISE -> R.string.prayer_sunrise
        PrayerName.DHUHR -> R.string.prayer_dhuhr
        PrayerName.ASR -> R.string.prayer_asr
        PrayerName.MAGHRIB -> R.string.prayer_maghrib
        PrayerName.ISHA -> R.string.prayer_isha
    },
)

@Composable
private fun Header(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(icon), null, GlanceModifier.size(16.dp), colorFilter = ColorFilter.tint(GlanceTheme.colors.primary))
        Spacer(GlanceModifier.width(6.dp))
        Text(text, style = ts(12, GlanceTheme.colors.onSurfaceVariant, bold = true), maxLines = 1)
    }
}

// ---- 1. Daily verse card (4×2) --------------------------------------------------------------

class VerseWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent { NoorGlanceTheme { VerseContent(d.ctx, d) } }
    }
}

@Composable
private fun VerseContent(context: Context, d: WidgetData) {
    val roomy = LocalSize.current.height >= 160.dp
    Card(16) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.defaultWeight()) { Header(R.drawable.ic_noor_widget_star, context.getString(R.string.home_reminder)) }
                Image(
                    ImageProvider(R.drawable.ic_widget_next), context.getString(R.string.cd_next_reminder),
                    GlanceModifier.size(28.dp).padding(4.dp).clickable(actionRunCallback<NextReminderAction>()),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            val c = d.content
            Column(GlanceModifier.defaultWeight().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                if (c == null) {
                    Text(context.getString(R.string.home_reminder_empty), style = ts(13, GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center))
                } else {
                    // Scripture is never truncated: show only what fits whole (07 §2).
                    val showAr = d.showArabic && roomy && c.arabicForDisplay.length <= 150
                    val tr = d.translationText?.takeIf { it.length <= if (roomy) 260 else 140 }
                    if (showAr) {
                        Text(c.arabicForDisplay, style = ts(18, GlanceTheme.colors.onSurface, align = TextAlign.Center))
                        Spacer(GlanceModifier.height(6.dp))
                    }
                    when {
                        tr != null -> Text(tr, style = ts(if (roomy) 15 else 14, GlanceTheme.colors.onSurface, align = TextAlign.Center))
                        !showAr -> Text(context.getString(R.string.widget_tap_to_read), style = ts(13, GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center))
                    }
                }
            }
            if (c != null) Text(d.reference.orEmpty(), style = ts(11, GlanceTheme.colors.primary, bold = true, align = TextAlign.Center), maxLines = 1, modifier = GlanceModifier.fillMaxWidth())
        }
    }
}

// ---- 2. Next prayer (2×2) -------------------------------------------------------------------

class NextPrayerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent { NoorGlanceTheme { NextPrayerCardContent(d.ctx, d) } }
    }
}

@Composable
private fun NextPrayerCardContent(context: Context, d: WidgetData) {
    Card {
        Column(GlanceModifier.fillMaxSize()) {
            val cur = d.current
            Header(cur?.let { prayerIcon(it.iconName) } ?: R.drawable.ic_wp_sun, context.getString(cur?.stateRes() ?: R.string.lock_now))
            Spacer(GlanceModifier.defaultWeight())
            if (cur == null) {
                Text(context.getString(R.string.home_prayer_setup), style = ts(13, GlanceTheme.colors.onSurfaceVariant))
            } else {
                Text(context.getString(cur.titleRes()), style = ts(24, GlanceTheme.colors.onSurface, bold = true), maxLines = 1)
                Text(if (cur.upcoming) context.getString(R.string.prayer_starts, d.time(cur.end)) else d.time(cur.start) + " – " + d.time(cur.end), style = ts(13, GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                AndroidRemoteViews(genericCountdown(context, cur.end, 15f))
            }
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

// ---- 3. Prayer times (4×2, horizontal; vertical list when narrow) --------------------------

class PrayerTimesWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent { NoorGlanceTheme { PrayerTimesCardContent(d.ctx, d) } }
    }
}

@Composable
private fun PrayerTimesCardContent(context: Context, d: WidgetData) {
    val wide = LocalSize.current.width >= 240.dp
    Card(12) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.defaultWeight()) { Header(R.drawable.ic_wp_sun, d.locationLabel ?: context.getString(R.string.prayer_today)) }
                Text(d.hijri, style = ts(11, GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
            }
            Spacer(GlanceModifier.height(8.dp))
            val prayers = d.times.filter { it.name.isPrayer }
            if (prayers.isEmpty()) {
                Text(context.getString(R.string.home_prayer_setup), style = ts(13, GlanceTheme.colors.onSurfaceVariant))
                return@Column
            }
            if (wide) {
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    prayers.forEach { p ->
                        val isNext = d.isCurrent(p)
                        Column(
                            GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(14.dp)
                                .background(if (isNext) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.widgetBackground)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fg = if (isNext) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface
                            Image(ImageProvider(prayerIcon(p.name)), null, GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(if (isNext) fg else GlanceTheme.colors.primary))
                            Spacer(GlanceModifier.height(4.dp))
                            Text(label(context, p.name), style = ts(12, fg, bold = isNext, align = TextAlign.Center), maxLines = 1)
                            Text(d.time(p.time), style = ts(13, fg, bold = true, align = TextAlign.Center), maxLines = 1)
                        }
                    }
                }
            } else {
                prayers.forEach { p ->
                    val isNext = d.isCurrent(p)
                    val fg = if (isNext) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface
                    Row(GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label(context, p.name), style = ts(13, fg, bold = isNext), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
                        Text(d.time(p.time), style = ts(13, fg, bold = isNext), maxLines = 1)
                    }
                }
            }
        }
    }
}

// ---- 4. Hijri date (2×2) --------------------------------------------------------------------

class HijriDateWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent { NoorGlanceTheme { HijriCardContent(d.ctx, d) } }
    }
}

@Composable
private fun HijriCardContent(context: Context, d: WidgetData) {
    Card {
        Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(R.drawable.ic_wp_moon, context.getString(R.string.widget_hijri_label))
            Spacer(GlanceModifier.defaultWeight())
            Text(d.hijriDay, style = ts(44, GlanceTheme.colors.primary, bold = true, align = TextAlign.Center), maxLines = 1)
            Text(d.hijriMonth, style = ts(15, GlanceTheme.colors.onSurface, bold = true, align = TextAlign.Center), maxLines = 1)
            Text(d.hijriYear, style = ts(12, GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text(d.gregorianShort, style = ts(11, GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center), maxLines = 1)
        }
    }
}

// ---- 5. Dashboard (4×2) ---------------------------------------------------------------------

class DashboardWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent { NoorGlanceTheme { DashboardCardContent(d.ctx, d) } }
    }
}

@Composable
private fun DashboardCardContent(context: Context, d: WidgetData) {
    Card {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(d.hijri, style = ts(13, GlanceTheme.colors.primary, bold = true), maxLines = 1)
                    Text(d.gregorianShort, style = ts(11, GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
                }
                val cur = d.current
                if (cur != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(context.getString(cur.titleRes()) + " · " + d.time(cur.shownTime), style = ts(14, GlanceTheme.colors.onSurface, bold = true), maxLines = 1)
                        AndroidRemoteViews(genericCountdown(context, cur.end, 12f))
                    }
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            Box(GlanceModifier.fillMaxWidth().height(1.dp).background(GlanceTheme.colors.surfaceVariant)) {}
            Spacer(GlanceModifier.height(8.dp))
            val text = (d.translationText ?: d.content?.arabicForDisplay)?.takeIf { it.length <= 180 }
            Column(GlanceModifier.defaultWeight().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (d.content != null) {
                    Text(text ?: context.getString(R.string.widget_tap_to_read), style = ts(13, if (text != null) GlanceTheme.colors.onSurface else GlanceTheme.colors.onSurfaceVariant))
                    Spacer(GlanceModifier.height(4.dp))
                    Text(d.reference.orEmpty(), style = ts(11, GlanceTheme.colors.primary, bold = true), maxLines = 1)
                } else {
                    Text(context.getString(R.string.home_reminder_empty), style = ts(12, GlanceTheme.colors.onSurfaceVariant))
                }
            }
        }
    }
}

private fun genericCountdown(context: Context, target: java.time.ZonedDateTime, sizeSp: Float): android.widget.RemoteViews {
    val millis = (target.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0)
    return android.widget.RemoteViews(context.packageName, R.layout.widget_countdown_generic).apply {
        setChronometer(R.id.countdown, android.os.SystemClock.elapsedRealtime() + millis, context.getString(R.string.widget_left), true)
        setChronometerCountDown(R.id.countdown, true)
        setTextViewTextSize(R.id.countdown, android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
}

class VerseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = VerseWidget() }
class NextPrayerWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget() }
class PrayerTimesWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PrayerTimesWidget() }
class HijriDateWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = HijriDateWidget() }
class DashboardWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DashboardWidget() }
