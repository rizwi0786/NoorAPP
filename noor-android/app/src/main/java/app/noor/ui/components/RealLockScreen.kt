package app.noor.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.noor.R
import app.noor.domain.model.Wallpaper
import app.noor.platform.wallpaper.LockOverlayBuilder
import app.noor.platform.wallpaper.PatternRenderer
import app.noor.platform.wallpaper.ReminderOverlayRenderer
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.currentLocale
import app.noor.ui.util.is24Hour
import app.noor.ui.util.rememberNow
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Renders exactly what NOOR puts on the lock screen (same code as the live/static wallpaper). */
@Singleton
class LockPreviewRenderer @Inject constructor(
    private val overlays: LockOverlayBuilder,
    private val overlayRenderer: ReminderOverlayRenderer,
) {
    suspend fun render(wallpaper: Wallpaper, width: Int, height: Int): Bitmap {
        val overlay = overlays.build(live = true)
        return withContext(Dispatchers.Default) {
            val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            PatternRenderer.draw(c, width.toFloat(), height.toFloat(), wallpaper)
            overlay?.let { overlayRenderer.draw(c, width.toFloat(), height.toFloat(), it, bmp.copy(bmp.config ?: Bitmap.Config.ARGB_8888, false), wallpaper) }
            bmp
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UiEntryPoint {
    fun lockPreviewRenderer(): LockPreviewRenderer
}

/**
 * True lock-screen preview: NOOR's real rendering, plus a neutral stand-in for the phone's own
 * clock (Android/OEM draws that, so its exact style varies by phone).
 *
 * @param refreshKey change it to re-render (e.g. active reminder id, settings, minute).
 * @param framed draw inside a phone frame (for small previews).
 */
@Composable
fun RealLockScreen(wallpaper: Wallpaper, modifier: Modifier = Modifier, framed: Boolean = true, refreshKey: Any? = null) {
    val context = LocalContext.current
    val renderer = EntryPointAccessors.fromApplication(context.applicationContext, UiEntryPoint::class.java).lockPreviewRenderer()
    val now by rememberNow(false)
    val lang = currentLanguage()
    val locale = currentLocale()
    val use24 = is24Hour(null)
    val content: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            // Render at roughly screen density but capped so small previews stay cheap.
            val wPx = with(density) { maxWidth.roundToPx() }.coerceAtMost(1080)
            val hPx = (wPx * (maxHeight / maxWidth)).toInt().coerceAtLeast(1)
            val bitmap by produceState<ImageBitmap?>(null, wallpaper.id, wPx, hPx, refreshKey, now.minute) {
                value = runCatching { renderer.render(wallpaper, wPx, hPx).asImageBitmap() }.getOrNull()
            }
            bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                ?: WallpaperImage(wallpaper, Modifier.fillMaxSize())
            // Stand-in for the phone's own lock-screen clock.
            val scale = maxWidth.value / 360f
            Column(Modifier.align(Alignment.TopStart).padding(start = (24 * scale).dp, top = (56 * scale).dp)) {
                Text(
                    TimeFmt.date(now, true, app.noor.domain.model.ClockNumerals.LOCALE, lang, locale).uppercase(),
                    color = Color.White.copy(alpha = 0.7f), fontSize = (16 * scale).sp, fontFamily = FontFamily.Monospace,
                )
                Text(
                    TimeFmt.shortTime(now, use24, lang, locale),
                    color = Color.White.copy(alpha = 0.7f), fontSize = (36 * scale).sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Light,
                )
                Text(stringResource(R.string.preview_phone_clock), color = Color.White.copy(alpha = 0.5f), fontSize = (10 * scale).sp)
            }
        }
    }
    if (framed) {
        BoxWithConstraints(modifier.aspectRatio(9f / 19.5f)) {
            val w = maxWidth
            val shape = RoundedCornerShape(w * 0.13f)
            Box(
                Modifier.fillMaxSize().clip(shape).background(Color.Black).border(w * 0.022f, Color(0xFF1B1F1E), shape)
                    .padding(w * 0.022f).clip(RoundedCornerShape(w * 0.11f)),
            ) {
                content()
                Box(Modifier.align(Alignment.TopCenter).padding(top = w * 0.035f).clip(CircleShape).background(Color.Black).padding(w * 0.035f))
            }
        }
    } else {
        Box(modifier) { content() }
    }
}
