package app.noor.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import app.noor.R
import java.util.concurrent.ConcurrentHashMap

enum class FontScript { ARABIC, URDU, ENGLISH }

/**
 * Fonts the user can choose for reminder text, per script. All bundled, SIL Open Font License 1.1.
 *
 * Coverage was checked against every character in the content asset (tools: glyph-coverage script):
 * only fonts with all Qur'anic annotation marks (U+06D6–U+06ED etc.) are [quranSafe]. A non-safe
 * Arabic choice applies to hadith only; Qur'an verses keep Amiri Quran so marks are never broken.
 *
 * [sizeAdj] evens out the different optical sizes so every font reads at about the same size.
 */
enum class QuoteFont(
    val script: FontScript,
    @FontRes val res: Int,
    val displayName: String,
    val quranSafe: Boolean = true,
    val sizeAdj: Float = 1f,
) {
    // Arabic (Qur'an + hadith)
    AMIRI_QURAN(FontScript.ARABIC, R.font.amiri_quran, "Amiri Quran"),
    AMIRI(FontScript.ARABIC, R.font.amiri_regular, "Amiri"),
    SCHEHERAZADE(FontScript.ARABIC, R.font.scheherazade_new, "Scheherazade", sizeAdj = 1.04f),
    NASKH(FontScript.ARABIC, R.font.noto_naskh_arabic, "Noto Naskh", sizeAdj = 0.94f),
    LATEEF(FontScript.ARABIC, R.font.lateef, "Lateef", sizeAdj = 1.14f),
    // Arabic, hadith only (missing Qur'anic marks)
    REEM_KUFI(FontScript.ARABIC, R.font.reem_kufi, "Reem Kufi", quranSafe = false, sizeAdj = 0.92f),
    CAIRO(FontScript.ARABIC, R.font.cairo, "Cairo", quranSafe = false, sizeAdj = 0.86f),
    MARKAZI(FontScript.ARABIC, R.font.markazi_text, "Markazi", quranSafe = false, sizeAdj = 1.06f),
    RUQAA(FontScript.ARABIC, R.font.aref_ruqaa, "Aref Ruqaa", quranSafe = false),

    // Urdu
    NASTALIQ(FontScript.URDU, R.font.noto_nastaliq_urdu, "Noto Nastaliq"),
    GULZAR(FontScript.URDU, R.font.gulzar, "Gulzar", sizeAdj = 1.04f),
    URDU_NASKH(FontScript.URDU, R.font.noto_naskh_arabic, "Noto Naskh", sizeAdj = 1.04f),
    URDU_SCHEHERAZADE(FontScript.URDU, R.font.scheherazade_new, "Scheherazade", sizeAdj = 1.14f),
    URDU_LATEEF(FontScript.URDU, R.font.lateef, "Lateef", sizeAdj = 1.24f),
    URDU_AMIRI(FontScript.URDU, R.font.amiri_regular, "Amiri", sizeAdj = 1.08f),

    // English
    MANROPE(FontScript.ENGLISH, R.font.manrope, "Manrope"),
    CORMORANT(FontScript.ENGLISH, R.font.cormorant_garamond, "Cormorant", sizeAdj = 1.14f),
    PLAYFAIR(FontScript.ENGLISH, R.font.playfair_display, "Playfair"),
    LORA(FontScript.ENGLISH, R.font.lora, "Lora"),
    BASKERVILLE(FontScript.ENGLISH, R.font.libre_baskerville, "Baskerville", sizeAdj = 0.92f),
    POPPINS(FontScript.ENGLISH, R.font.poppins, "Poppins", sizeAdj = 0.94f),
    ;

    companion object {
        fun forScript(s: FontScript) = entries.filter { it.script == s }
    }
}

enum class QuoteTextSize(val scale: Float) { SMALL(0.88f), MEDIUM(1f), LARGE(1.14f) }

data class QuoteFontPrefs(
    val arabic: QuoteFont = QuoteFont.AMIRI_QURAN,
    val urdu: QuoteFont = QuoteFont.NASTALIQ,
    val english: QuoteFont = QuoteFont.MANROPE,
    val size: QuoteTextSize = QuoteTextSize.MEDIUM,
) {
    /** Qur'an always uses a font with complete Qur'anic marks. */
    val quran: QuoteFont get() = if (arabic.quranSafe) arabic else QuoteFont.AMIRI_QURAN
    /** Hadith Arabic: the chosen font (Amiri Quran's Uthmani forms are meant for the Qur'an → Amiri). */
    val hadith: QuoteFont get() = if (arabic == QuoteFont.AMIRI_QURAN) QuoteFont.AMIRI else arabic
}

/** Typeface / FontFamily caches for the quote fonts. */
object QuoteTypefaces {
    private val faces = ConcurrentHashMap<Int, Typeface>()
    private val families = ConcurrentHashMap<Int, FontFamily>()

    fun typeface(context: Context, font: QuoteFont): Typeface? =
        faces[font.res] ?: runCatching { ResourcesCompat.getFont(context, font.res) }.getOrNull()?.also { faces[font.res] = it }

    fun family(font: QuoteFont): FontFamily = families.getOrPut(font.res) { FontFamily(Font(font.res)) }
}
