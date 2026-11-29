@file:OptIn(ExperimentalTextApi::class)

package app.noor.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.noor.R
import app.noor.domain.model.ClockFont

private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Manrope = FontFamily(
    variable(R.font.manrope, 300), variable(R.font.manrope, 400), variable(R.font.manrope, 500),
    variable(R.font.manrope, 600), variable(R.font.manrope, 700), variable(R.font.manrope, 800),
)

val Cormorant = FontFamily(
    variable(R.font.cormorant_garamond, 300), variable(R.font.cormorant_garamond, 400), variable(R.font.cormorant_garamond, 500),
    variable(R.font.cormorant_garamond, 600), variable(R.font.cormorant_garamond, 700),
)

/** Amiri Quran: designed for Uthmani script with full tashkeel and Quranic marks. */
val AmiriQuran = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal))
val Amiri = FontFamily(Font(R.font.amiri_regular, FontWeight.Normal))
val NaskhArabic = FontFamily(
    variable(R.font.noto_naskh_arabic, 400), variable(R.font.noto_naskh_arabic, 500),
    variable(R.font.noto_naskh_arabic, 600), variable(R.font.noto_naskh_arabic, 700),
)
val NastaliqUrdu = FontFamily(
    variable(R.font.noto_nastaliq_urdu, 400), variable(R.font.noto_nastaliq_urdu, 500),
    variable(R.font.noto_nastaliq_urdu, 600), variable(R.font.noto_nastaliq_urdu, 700),
)

fun clockFontFamily(font: ClockFont): FontFamily = when (font) {
    ClockFont.MODERN -> Manrope
    ClockFont.ELEGANT_SERIF -> Cormorant
    ClockFont.MONO -> FontFamily.Monospace
    ClockFont.THIN -> Manrope
}

val NoorTypography = Typography(
    displayLarge = TextStyle(fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 64.sp, lineHeight = 68.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 48.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = Cormorant, fontWeight = FontWeight.Medium, fontSize = 38.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = Cormorant, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Cormorant, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

/** Religious text styles. Presentation only — source text is never transformed. */
object ScriptStyles {
    private val generous = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    /** The user's quote fonts (snapshot state: text recomposes when the choice changes). */
    var prefs by androidx.compose.runtime.mutableStateOf(QuoteFontPrefs())

    private fun sz(base: Float, font: QuoteFont) = (base * font.sizeAdj * prefs.size.scale).sp
    private val urduLine get() = if (prefs.urdu == QuoteFont.NASTALIQ || prefs.urdu == QuoteFont.GULZAR) 2.3.em else 1.9.em

    val quran get() = TextStyle(fontFamily = QuoteTypefaces.family(prefs.quran), fontSize = sz(26f, prefs.quran), lineHeight = 2.05.em, textDirection = TextDirection.Rtl, lineHeightStyle = generous)
    val quranLarge get() = quran.copy(fontSize = sz(32f, prefs.quran))
    val arabic get() = TextStyle(fontFamily = QuoteTypefaces.family(prefs.hadith), fontSize = sz(22f, prefs.hadith), lineHeight = 1.9.em, textDirection = TextDirection.Rtl, lineHeightStyle = generous)
    val urdu get() = TextStyle(fontFamily = QuoteTypefaces.family(prefs.urdu), fontSize = sz(18f, prefs.urdu), lineHeight = urduLine, textDirection = TextDirection.Rtl, lineHeightStyle = generous)
    val urduLarge get() = urdu.copy(fontSize = sz(21f, prefs.urdu))
    val english get() = TextStyle(fontFamily = QuoteTypefaces.family(prefs.english), fontSize = sz(16f, prefs.english), lineHeight = 1.6.em, textDirection = TextDirection.Ltr)
    val englishLarge get() = english.copy(fontSize = sz(18f, prefs.english))
}
