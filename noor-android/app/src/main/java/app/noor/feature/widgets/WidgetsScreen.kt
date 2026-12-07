package app.noor.feature.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.noor.R
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.NoorTopBar
import app.noor.widget.DashboardWidgetReceiver
import app.noor.widget.HijriDateWidgetReceiver
import app.noor.widget.NameWidgetReceiver
import app.noor.widget.QiblaWidgetReceiver
import app.noor.widget.NextPrayerWidgetReceiver
import app.noor.widget.PrayerTimesWidgetReceiver
import app.noor.widget.TasbihState
import app.noor.widget.TasbihStore
import app.noor.widget.TasbihWidgetReceiver
import app.noor.widget.TransparentVerseWidgetReceiver
import app.noor.widget.VerseWidgetReceiver
import app.noor.widget.WidgetArt
import app.noor.widget.WidgetData
import app.noor.widget.WidgetKind
import app.noor.widget.draw
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/** One widget of the gallery: its picture is drawn [w] × [h] dp, about the size it is first placed at. */
private class Entry(
    val kind: WidgetKind,
    @StringRes val name: Int,
    @StringRes val description: Int,
    val receiver: Class<out GlanceAppWidgetReceiver>,
    val w: Float,
    val h: Float,
)

/** The ones that build a habit first. */
private val entries = listOf(
    Entry(WidgetKind.TRACKER, R.string.widget_prayer_times_name, R.string.widget_prayer_times_desc, PrayerTimesWidgetReceiver::class.java, 328f, 150f),
    Entry(WidgetKind.TASBIH, R.string.widget_tasbih_name, R.string.widget_tasbih_desc, TasbihWidgetReceiver::class.java, 156f, 156f),
    Entry(WidgetKind.REMINDER, R.string.widget_verse_name, R.string.widget_verse_desc, VerseWidgetReceiver::class.java, 328f, 236f),
    Entry(WidgetKind.PRAYER, R.string.widget_next_prayer_name, R.string.widget_next_prayer_desc, NextPrayerWidgetReceiver::class.java, 156f, 156f),
    Entry(WidgetKind.QIBLA, R.string.widget_qibla_name, R.string.widget_qibla_desc, QiblaWidgetReceiver::class.java, 156f, 156f),
    Entry(WidgetKind.NAME, R.string.widget_name_name, R.string.widget_name_desc, NameWidgetReceiver::class.java, 156f, 156f),
    Entry(WidgetKind.HIJRI, R.string.widget_hijri_name, R.string.widget_hijri_desc, HijriDateWidgetReceiver::class.java, 156f, 156f),
    Entry(WidgetKind.OVERVIEW, R.string.widget_dashboard_name, R.string.widget_dashboard_desc, DashboardWidgetReceiver::class.java, 328f, 150f),
    Entry(WidgetKind.REMINDER_PLAIN, R.string.widget_transparent_verse_name, R.string.widget_transparent_verse_desc, TransparentVerseWidgetReceiver::class.java, 328f, 150f),
)

/**
 * Every home-screen widget, drawn with the user's own data as it will look once placed, with a
 * button that asks the home screen to add it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val data by produceState<WidgetData?>(null) { value = withContext(Dispatchers.Default) { runCatching { WidgetData.load(app) }.getOrNull() } }
    val tasbih by remember { TasbihStore.state(app) }.collectAsState()
    val fonts = remember { WidgetArt.Fonts(app) }
    val canPin = remember { runCatching { AppWidgetManager.getInstance(app).isRequestPinAppWidgetSupported }.getOrDefault(false) }

    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.widgets_title), onBack) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Text(stringResource(R.string.widgets_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!canPin) item { InfoNote(stringResource(R.string.widgets_add_manual)) }
            items(entries, key = { it.kind.name }) { e ->
                WidgetCard(e, data, tasbih, fonts, canPin, onAdd = { pin(app, e.receiver) }, onTry = { if (e.kind == WidgetKind.TASBIH) TasbihStore.tap(app) })
            }
        }
    }
}

@Composable
private fun WidgetCard(e: Entry, data: WidgetData?, tasbih: TasbihState, fonts: WidgetArt.Fonts, canPin: Boolean, onAdd: () -> Unit, onTry: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Text(stringResource(e.name), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(e.description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        // A patch of "home screen" for the widget to sit on.
        BoxWithConstraints(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2B3A48), Color(0xFF465A6C))))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            val w = min(e.w, maxWidth.value)
            val scale = min(LocalDensity.current.density, 3f)
            // Only the tasbih picture depends on the count.
            val count = if (e.kind == WidgetKind.TASBIH) tasbih else TasbihState()
            var picture by remember { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(data, count, w) {
                picture = data?.let { d -> withContext(Dispatchers.Default) { runCatching { d.draw(e.kind, w, e.h, scale, fonts, count, still = true).bitmap.asImageBitmap() }.getOrNull() } }
            }
            val frame = Modifier.width(w.dp).height(e.h.dp)
            when (val p = picture) {
                null -> Box(frame)
                // The counter can be tried right here.
                else -> Image(p, contentDescription = null, modifier = if (e.kind == WidgetKind.TASBIH) frame.clip(RoundedCornerShape(24.dp)).clickable(onClick = onTry) else frame)
            }
        }
        if (canPin) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.widgets_add))
            }
        }
    }
}

/** Asks the home screen to place the widget; it shows its own "add" sheet. */
private fun pin(context: Context, receiver: Class<out GlanceAppWidgetReceiver>) {
    runCatching { AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, receiver), null, null) }
}
