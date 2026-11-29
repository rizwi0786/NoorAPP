package app.noor.platform.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import app.noor.domain.model.PatternKind
import app.noor.domain.model.Wallpaper
import app.noor.domain.model.WallpaperCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * User-chosen photos used as NOOR wallpapers (personal use; picked with the system photo picker,
 * so no storage permission is needed). Copied into app-private storage, downscaled, EXIF-rotated.
 */
object PhotoWallpapers {
    private const val PREFIX = "PHOTO-"
    @Volatile private var dir: File? = null
    private val _photos = MutableStateFlow<List<Wallpaper>>(emptyList())
    val photos: StateFlow<List<Wallpaper>> = _photos.asStateFlow()
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun init(context: Context) {
        dir = File(context.filesDir, "photos").apply { mkdirs() }
        reload()
    }

    fun isPhoto(id: String) = id.startsWith(PREFIX)

    fun byId(id: String): Wallpaper? = _photos.value.firstOrNull { it.id == id }

    private fun wallpaperFor(file: File) = Wallpaper(
        id = PREFIX + file.nameWithoutExtension,
        title = "photo",
        category = WallpaperCategory.PHOTOS,
        pattern = PatternKind.PHOTO,
        paletteIndex = 1,
        seed = 0,
        isAmoled = false,
        licenseName = "Your photo (personal use)",
        attribution = "Chosen from your gallery",
    )

    private fun reload() {
        val d = dir ?: return
        _photos.value = d.listFiles { f -> f.extension == "jpg" }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .map(::wallpaperFor)
    }

    /** Copies the picked image (downscaled to ≤2560 px, orientation fixed). Returns the new wallpaper. */
    suspend fun add(context: Context, uri: Uri): Wallpaper? = withContext(Dispatchers.IO) {
        val d = dir ?: return@withContext null
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2560) sample *= 2
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: return@runCatching null
            val rotation = resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            val upright = if (rotation != 0f) Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation) }, true) else decoded
            val file = File(d, UUID.randomUUID().toString().take(12) + ".jpg")
            file.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            reload()
            wallpaperFor(file)
        }.getOrNull()
    }

    fun delete(id: String) {
        val d = dir ?: return
        File(d, id.removePrefix(PREFIX) + ".jpg").delete()
        cache.snapshot().keys.filter { it.startsWith(id) }.forEach { cache.remove(it) }
        reload()
    }

    private fun load(id: String, targetMax: Int): Bitmap? {
        val key = "$id@${(targetMax / 256 + 1) * 256}"
        cache.get(key)?.let { return it }
        val f = File(dir ?: return null, id.removePrefix(PREFIX) + ".jpg")
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetMax) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    /** Centre-crops the photo to the canvas and adds a soft top scrim so status-bar icons stay legible. */
    fun draw(canvas: Canvas, w: Float, h: Float, wallpaper: Wallpaper) {
        val bmp = load(wallpaper.id, max(w, h).toInt())
        if (bmp == null) {
            canvas.drawColor(0xFF0E1B18.toInt()); return
        }
        val scale = max(w / bmp.width, h / bmp.height)
        val dw = bmp.width * scale; val dh = bmp.height * scale
        val m = Matrix().apply { postScale(scale, scale); postTranslate((w - dw) / 2f, (h - dh) / 2f) }
        canvas.drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        canvas.drawRect(0f, 0f, w, h * 0.22f, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.22f, 0x59000000, 0x00000000, Shader.TileMode.CLAMP)
        })
    }
}
