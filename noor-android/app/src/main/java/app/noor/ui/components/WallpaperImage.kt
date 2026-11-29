package app.noor.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import app.noor.domain.model.Wallpaper
import app.noor.platform.wallpaper.PatternRenderer
import app.noor.platform.wallpaper.WallpaperCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bounded in-memory cache of rendered wallpaper previews (~24 MB). */
object WallpaperBitmapCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun get(wallpaper: Wallpaper, widthPx: Int): Bitmap {
        // Quantize so similar sizes share entries.
        val w = when {
            widthPx <= 280 -> 270
            widthPx <= 560 -> 540
            else -> 900
        }
        val h = (w * 2.16f).toInt()
        val key = "${wallpaper.id}@$w"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.Default) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            PatternRenderer.draw(Canvas(bmp), w.toFloat(), h.toFloat(), wallpaper)
            cache.put(key, bmp)
            bmp
        }
    }

    fun clear() = cache.evictAll()
}

/** Async preview of a NOOR wallpaper; shows the palette gradient while rendering off the main thread. */
@Composable
fun WallpaperImage(wallpaper: Wallpaper, modifier: Modifier = Modifier, contentDescription: String? = null) {
    BoxWithConstraints(modifier) {
        val px = with(LocalDensity.current) { maxWidth.roundToPx() }
        var bitmap by remember(wallpaper.id, px) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(wallpaper.id, px) {
            bitmap = WallpaperBitmapCache.get(wallpaper, px).asImageBitmap()
        }
        val p = WallpaperCatalog.palette(wallpaper)
        Crossfade(bitmap, animationSpec = tween(220), label = "wp") { img ->
            if (img == null) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(p.skyTop), Color(p.skyBottom)))))
            } else {
                Image(img, contentDescription, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}
