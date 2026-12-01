package app.noor.widget

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.noor.MainActivity
import app.noor.R
import app.noor.ui.util.shownTime
import app.noor.ui.util.titleRes
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.PrayerName
import java.time.Instant
import java.time.ZonedDateTime

// ---- Nothing-inspired design tokens ------------------------------------------------------------

private val White = Color(0xFFF5F5F5)
private val Grey = Color(0xFF9A9A9A)
private val Dim = Color(0xFF5E5E5E)
private val Gold = Color(0xFFE6C77E)

private fun style(size: TextUnit, color: Color = White, bold: Boolean = false, align: TextAlign = TextAlign.Start, medium: Boolean = false) =
    TextStyle(
        color = ColorProvider(color),
        fontSize = size,
        fontWeight = if (bold) FontWeight.Bold else if (medium) FontWeight.Medium else FontWeight.Normal,
        textAlign = align,
        fontFamily = FontFamily.SansSerif,
    )

private fun prayerLabel(context: Context, p: PrayerName): String = context.getString(
    when (p) {
        PrayerName.FAJR -> R.string.prayer_fajr
        PrayerName.SUNRISE -> R.string.prayer_sunrise
        PrayerName.DHUHR -> R.string.prayer_dhuhr
        PrayerName.ASR -> R.string.prayer_asr
        PrayerName.MAGHRIB -> R.string.prayer_maghrib
        PrayerName.ISHA -> R.string.prayer_isha
    },
)

/** Dark rounded tile, like Nothing OS widgets. Tapping opens NOOR. */
@Composable
private fun Tile(padding: Dp = 16.dp, content: @Composable () -> Unit) {
    Box(
        GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_tile)).padding(padding)
            .clickable(actionStartActivity<MainActivity>()),
    ) { content() }
}

@Composable
private fun Label(text: String, color: Color = Grey) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.ic_noor_widget_star), contentDescription = null, modifier = GlanceModifier.size(12.dp))
        Spacer(GlanceModifier.width(5.dp))
        Text(text, style = style(12.sp, color, medium = true), maxLines = 1)
    }
}

/** Big dot-matrix numerals rendered as an image. */
@Composable
private fun DotText(text: String, height: Dp, color: Color = White, description: String) {
    Image(
        provider = ImageProvider(DotMatrix.render(text, color.toArgb())),
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = GlanceModifier.height(height),
    )
}

/** Live countdown via the platform Chronometer: ticks every second with no widget updates. */
private fun countdownViews(context: Context, target: ZonedDateTime, sizeSp: Float, color: Int): RemoteViews {
    val millis = (target.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0)
    return RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        setChronometer(R.id.countdown, SystemClock.elapsedRealtime() + millis, context.getString(R.string.widget_left), true)
        setChronometerCountDown(R.id.countdown, true)
        setTextViewTextSize(R.id.countdown, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(R.id.countdown, color)
    }
}

/** Duolingo-style row: one dot per prayer — filled = time has passed, gold = ongoing, ring = later. */
@Composable
private fun PrayerDots(context: Context, d: WidgetData) {
    val prayers = d.times.filter { it.name.isPrayer }
    if (prayers.isEmpty()) return
    val now = Instant.now()
    Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        prayers.forEach { p ->
            val isNext = d.isCurrent(p)
            val passed = !p.time.toInstant().isAfter(now)
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(prayerLabel(context, p.name).take(1), style = style(10.sp, if (isNext) Gold else Grey, align = TextAlign.Center), maxLines = 1)
                Spacer(GlanceModifier.height(3.dp))
                Image(
                    ImageProvider(
                        when {
                            isNext -> R.drawable.widget_dot_next
                            passed -> R.drawable.widget_dot_done
                            else -> R.drawable.widget_dot_todo
                        },
                    ),
                    contentDescription = prayerLabel(context, p.name),
                    modifier = GlanceModifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun NoLocation(context: Context) {
    Text(context.getString(R.string.home_prayer_setup), style = style(13.sp, Grey))
}

// ---- 1. Verse (transparent, sits on the wallpaper) -----------------------------------------------

class TransparentVerseWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        provideContent { ReminderContent(data.ctx, data) }
    }
}

@Composable
private fun ReminderContent(context: Context, d: WidgetData) {
    val roomy = LocalSize.current.height >= 160.dp
    Box(GlanceModifier.fillMaxSize().padding(horizontal = 8.dp).clickable(actionStartActivity<MainActivity>())) {
        AndroidRemoteViews(quoteViews(context, d, roomy), GlanceModifier.fillMaxSize())
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            Image(
                ImageProvider(R.drawable.ic_widget_next),
                contentDescription = context.getString(R.string.cd_next_reminder),
                modifier = GlanceModifier.size(30.dp).padding(4.dp).clickable(actionRunCallback<NextReminderAction>()),
            )
        }
    }
}

/**
 * Text-only verse with a soft shadow for legibility on any wallpaper. Scripture is never truncated
 * (07 §2): only what fits whole is shown, otherwise the reference with "tap to read".
 */
private fun quoteViews(context: Context, d: WidgetData, roomy: Boolean): RemoteViews {
    val rv = RemoteViews(context.packageName, R.layout.widget_quote)
    val c = d.content
    if (c == null) {
        rv.setTextViewText(R.id.quote_arabic, "")
        rv.setTextViewText(R.id.quote_translation, context.getString(R.string.home_reminder_empty))
        rv.setTextViewText(R.id.quote_reference, "")
        return rv
    }
    val arabicBudget = if (roomy) 170 else 90
    val translationBudget = if (roomy) 260 else 130
    val showAr = d.showArabic && c.arabicForDisplay.length <= arabicBudget
    val tr = d.translationText?.takeIf { it.length <= translationBudget }
    rv.setTextViewText(R.id.quote_arabic, if (showAr) c.arabicForDisplay else "")
    rv.setViewVisibility(R.id.quote_arabic, if (showAr) android.view.View.VISIBLE else android.view.View.GONE)
    rv.setTextViewText(
        R.id.quote_translation,
        when {
            tr != null -> if (d.translation == ContentLanguage.URDU) "”$tr“" else "“$tr”"
            !showAr -> context.getString(R.string.widget_tap_to_read)
            else -> ""
        },
    )
    if (d.translation == ContentLanguage.URDU) rv.setInt(R.id.quote_translation, "setTextDirection", android.view.View.TEXT_DIRECTION_RTL)
    val ref = d.reference.orEmpty()
    rv.setTextViewText(R.id.quote_reference, "[$ref]")
    rv.setTextViewTextSize(R.id.quote_arabic, TypedValue.COMPLEX_UNIT_SP, if (roomy) 26f else 21f)
    rv.setTextViewTextSize(R.id.quote_translation, TypedValue.COMPLEX_UNIT_SP, if (roomy) 17f else 15f)
    return rv
}

class NextReminderAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.widgetDeps().coordinator().nextNow()
        NoorWidgets.updateAll(context)
    }
}

// ---- 2. Next prayer (2×2) --------------------------------------------------------------------

class DotNextPrayerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        provideContent { NextPrayerContent(data.ctx, data) }
    }
}

@Composable
private fun NextPrayerContent(context: Context, d: WidgetData) {
    Tile {
        Column(GlanceModifier.fillMaxSize()) {
            val cur = d.current
            if (cur == null) {
                Label(context.getString(R.string.lock_now)); Spacer(GlanceModifier.height(8.dp)); NoLocation(context); return@Column
            }
            Label(context.getString(cur.titleRes()), Gold)
            Spacer(GlanceModifier.defaultWeight())
            val (digits, ampm) = d.dotTime(cur.shownTime)
            Row(verticalAlignment = Alignment.Bottom) {
                DotText(digits, 40.dp, description = d.time(cur.shownTime))
                if (ampm != null) { Spacer(GlanceModifier.width(4.dp)); Text(ampm, style = style(11.sp, Grey)) }
            }
            Spacer(GlanceModifier.height(4.dp))
            AndroidRemoteViews(countdownViews(context, cur.end, 13f, Grey.toArgb()))
            Spacer(GlanceModifier.defaultWeight())
            PrayerDots(context, d)
        }
    }
}

// ---- 4. Hijri date (2×2) --------------------------------------------------------------------

class DotHijriWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        provideContent { HijriContent(data.ctx, data) }
    }
}

@Composable
private fun HijriContent(context: Context, d: WidgetData) {
    Tile {
        Column(GlanceModifier.fillMaxSize()) {
            Label(context.getString(R.string.widget_hijri_label))
            Spacer(GlanceModifier.defaultWeight())
            DotText(d.hijriDay, 46.dp, Gold, description = d.hijri)
            Spacer(GlanceModifier.height(6.dp))
            Text(d.hijriMonth, style = style(16.sp, White, bold = true), maxLines = 1)
            Text(d.hijriYear, style = style(12.sp, Grey), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Text(d.gregorianShort, style = style(11.sp, Dim), maxLines = 1)
        }
    }
}

// ---- 5. Dashboard (4×2) ---------------------------------------------------------------------

class DotDashboardWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        provideContent { DashboardContent(data.ctx, data) }
    }
}

@Composable
private fun DashboardContent(context: Context, d: WidgetData) {
    Tile {
        Row(GlanceModifier.fillMaxSize()) {
            Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                val cur = d.current
                if (cur == null) {
                    Label(context.getString(R.string.lock_now)); Spacer(GlanceModifier.height(8.dp)); NoLocation(context)
                } else {
                    Label(context.getString(cur.titleRes()), Gold)
                    Spacer(GlanceModifier.defaultWeight())
                    val (digits, ampm) = d.dotTime(cur.shownTime)
                    Row(verticalAlignment = Alignment.Bottom) {
                        DotText(digits, 40.dp, description = d.time(cur.shownTime))
                        if (ampm != null) { Spacer(GlanceModifier.width(4.dp)); Text(ampm, style = style(11.sp, Grey)) }
                    }
                    Spacer(GlanceModifier.height(2.dp))
                    AndroidRemoteViews(countdownViews(context, cur.end, 13f, Grey.toArgb()))
                    Spacer(GlanceModifier.defaultWeight())
                    PrayerDots(context, d)
                }
            }
            Spacer(GlanceModifier.width(14.dp))
            Box(GlanceModifier.width(1.dp).fillMaxHeight().background(ImageProvider(R.drawable.widget_divider))) {}
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.width(96.dp).fillMaxHeight()) {
                Label(context.getString(R.string.widget_hijri_label))
                Spacer(GlanceModifier.defaultWeight())
                DotText(d.hijriDay, 40.dp, Gold, description = d.hijri)
                Spacer(GlanceModifier.height(4.dp))
                Text(d.hijriMonth, style = style(13.sp, White, bold = true), maxLines = 1)
                Text(d.hijriYear, style = style(11.sp, Grey), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Text(d.gregorianShort, style = style(10.sp, Dim), maxLines = 1)
            }
        }
    }
}

// ---- Receivers (special styles) --------------------------------------------------------------

class TransparentVerseWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TransparentVerseWidget() }
class DotNextPrayerWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DotNextPrayerWidget() }
class DotHijriWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DotHijriWidget() }
class DotDashboardWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DotDashboardWidget() }
