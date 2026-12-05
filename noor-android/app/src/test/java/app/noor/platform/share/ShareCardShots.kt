package app.noor.platform.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import app.noor.R
import app.noor.platform.wallpaper.WallpaperCatalog
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders share images off-device to app/build/nightclock-shots, for design review. Uses real items
 * from the content asset (never made-up text). Skipped unless run with -Pnoor.shots=true.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [35])
class ShareCardShots {
    @Before fun only() = assumeTrue(System.getProperty("noor.shots") == "true")

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun font(id: Int) = ResourcesCompat.getFont(context, id)

    private val items: Map<String, JSONObject> by lazy {
        val j = JSONObject(File("src/main/assets/content/noor_content.json").readText())
        val a = j.getJSONArray("items")
        (0 until a.length()).map { a.getJSONObject(it) }.associateBy { it.getString("id") }
    }

    private fun card(id: String, urdu: Boolean = false, arabicLabels: Boolean = false, arabic: Boolean = true, translation: Boolean = true): ShareCard {
        val o = items.getValue(id)
        val quran = o.getString("type") == "QURAN"
        val en = !urdu
        return ShareCard(
            kicker = when { arabicLabels && quran -> "القرآن الكريم"; arabicLabels -> "حديث شريف"; quran -> "THE NOBLE QUR'AN"; else -> "HADITH" },
            heading = if (quran) o.getString("surahAr") else null,
            basmala = null,
            arabic = if (arabic) o.getString("ar") else null,
            arabicFace = font(if (quran) R.font.amiri_quran else R.font.amiri_regular),
            translation = if (translation) o.getString(if (en) "en" else "ur") else null,
            translationFace = font(if (en) R.font.manrope else R.font.noto_nastaliq_urdu),
            translationRtl = urdu,
            translationLineSpacing = if (urdu) 1.4f else 1.3f,
            reference = if (quran) "${o.getString("surahEn")} ${o.getString("ref")}" else o.getString("attributionEn"),
            grade = if (quran) null else o.optString("gradeEn").takeIf { it.isNotBlank() }?.let { "Grade (as published): $it" },
            credit = if (quran) "Tanzil Quran Text (Uthmani)  ·  ${o.getString(if (en) "sourceEn" else "sourceUr")}" else "HadeethEnc.com",
            rtlLabels = arabicLabels,
            labelFace = font(if (arabicLabels) R.font.noto_naskh_arabic else R.font.poppins),
            headingFace = font(R.font.amiri_regular),
        )
    }

    /** Several images side by side on one sheet, each [w] px wide. */
    private fun sheet(name: String, w: Int, shots: List<Bitmap>) {
        val gap = 12
        val h = shots.maxOf { it.height }
        val out = Bitmap.createBitmap(shots.size * (w + gap) + gap, h + gap * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF2A2A2A.toInt())
        shots.forEachIndexed { i, b ->
            val x = gap + i * (w + gap).toFloat()
            c.drawBitmap(b, null, RectF(x, gap.toFloat(), x + w, gap + b.height * (w.toFloat() / b.width)), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val dir = File("build/nightclock-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val wallpaper get() = WallpaperCatalog.all[120]

    private fun r(card: ShareCard, s: ShareStyle, f: ShareFormat, w: Int = 540) = ShareCardRenderer.render(card, s, f, w, wallpaper)

    @Test fun styles() = sheet("share_styles", 540, ShareStyle.entries.map { r(card("QUR-002-186"), it, ShareFormat.POST) })

    @Test fun shapes() = sheet("share_shapes", 540, ShareFormat.entries.map { r(card("HAD-0045"), ShareStyle.EMERALD, it) })

    @Test fun urduAndArabicLabels() = sheet(
        "share_urdu", 540,
        listOf(
            r(card("QUR-002-186", urdu = true), ShareStyle.MIDNIGHT, ShareFormat.POST),
            r(card("HAD-0045", urdu = true, arabicLabels = true), ShareStyle.PARCHMENT, ShareFormat.STORY),
            r(card("QUR-002-186", translation = false), ShareStyle.BLACK, ShareFormat.SQUARE),
            r(card("HAD-0045", arabic = false), ShareStyle.WALLPAPER, ShareFormat.SQUARE),
        ),
    )

    /** The longest hadith in the asset: the image must grow rather than cut the text. */
    @Test fun longest() {
        val id = items.values.filter { it.getString("type") == "HADITH" }.maxBy { it.getString("ar").length + it.getString("en").length }.getString("id")
        sheet("share_longest", 540, listOf(r(card(id), ShareStyle.EMERALD, ShareFormat.SQUARE), r(card(id, urdu = true), ShareStyle.PARCHMENT, ShareFormat.POST)))
    }

    @Test fun full() = sheet("share_full_post", 1080, listOf(r(card("QUR-002-186"), ShareStyle.EMERALD, ShareFormat.POST, 1080)))
}
