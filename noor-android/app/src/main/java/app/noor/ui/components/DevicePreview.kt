package app.noor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.noor.R
import app.noor.domain.model.ClockPosition
import app.noor.domain.model.ClockPreferences
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.PrayerTime
import app.noor.domain.model.PreviewElements
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.Wallpaper
import app.noor.ui.theme.AmiriQuran
import app.noor.ui.theme.Amiri
import app.noor.ui.theme.Manrope
import app.noor.ui.theme.NastaliqUrdu
import app.noor.ui.theme.NoorPalette
import app.noor.ui.util.TimeFmt
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.currentLocale
import app.noor.ui.util.label
import java.time.ZonedDateTime

/**
 * Device-like lock-screen *preview* (S05). Clearly labelled as a preview: the real system lock
 * screen is drawn by Android/OEM System UI and only the wallpaper (with any baked-in reminder)
 * is under NOOR's control.
 */
@Composable
fun LockScreenPreview(
    wallpaper: Wallpaper?,
    clock: ClockPreferences,
    now: ZonedDateTime,
    content: ReligiousContent?,
    translation: ContentLanguage,
    showArabic: Boolean,
    nextPrayer: PrayerTime?,
    elements: PreviewElements,
    modifier: Modifier = Modifier,
    aod: Boolean = false,
    showLabel: Boolean = true,
) {
    val uiLang = currentLanguage()
    BoxWithConstraints(modifier.aspectRatio(9f / 19.5f)) {
        val w = maxWidth
        val frameH = maxHeight
        val shape = RoundedCornerShape(w * 0.13f)
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Color.Black)
                .border(w * 0.022f, Color(0xFF1B1F1E), shape)
                .padding(w * 0.022f)
                .clip(RoundedCornerShape(w * 0.11f)),
        ) {
            if (!aod && wallpaper != null) {
                WallpaperImage(wallpaper, Modifier.fillMaxSize())
                // Top scrim for clock legibility over imagery (04 §1 dynamic contrast).
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x66000000), 0.35f to Color.Transparent, 0.7f to Color.Transparent, 1f to Color(0x55000000))))
            }
            // Camera cutout
            Box(Modifier.align(Alignment.TopCenter).padding(top = w * 0.035f).size(w * 0.07f).clip(CircleShape).background(Color.Black))

            val topFraction = when (clock.position) {
                ClockPosition.TOP -> 0.09f
                ClockPosition.UPPER_THIRD -> 0.15f
                ClockPosition.CENTER -> 0.3f
            }
            if (elements.showClock) {
                ClockDisplay(
                    // Stands in for the phone's own lock-screen clock: time only, so the preview never shows two dates.
                    prefs = (if (aod) clock.copy(showSeconds = false, weight = minOf(clock.weight, 300)) else clock)
                        .copy(showDate = false, showWeekday = false, showHijriDate = false),
                    now = now,
                    baseSize = w.value * 0.2f,
                    colorOverride = if (aod) Color(0xFFDADFDD) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = w * 0.08f)
                        .offset(y = frameH * topFraction),
                )
            }

            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = w * 0.07f).padding(bottom = frameH * 0.06f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(w * 0.035f),
            ) {
                if (elements.showReminder && content != null) {
                    PreviewReminder(content, translation, showArabic, uiLang, w.value, aod, if (clock.showHijriDate) TimeFmt.hijri(now.toLocalDate(), clock.numerals, uiLang, currentLocale(), clock.hijriOffsetDays, clock.hijriCalendar) else null)
                }
                if (elements.showPrayer && nextPrayer != null) {
                    Row(
                        Modifier.clip(CircleShape).background(Color(if (aod) 0x00000000 else 0x66000000)).border(1.dp, Color(0x33FFFFFF), CircleShape)
                            .padding(horizontal = w * 0.045f, vertical = w * 0.018f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Mosque, null, tint = NoorPalette.Gold300, modifier = Modifier.size((w.value * 0.05f).dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(nextPrayer.name.label()), color = Color.White, fontSize = (w.value * 0.042f).sp, fontFamily = Manrope, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        TimeLabel(nextPrayer.time, style = TextStyle(fontFamily = Manrope, fontSize = (w.value * 0.042f).sp), color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }

            if (elements.showSafeArea) {
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = "safe area guides" }) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    val inset = Offset(size.width * 0.05f, size.height * 0.055f)
                    drawRect(Color(0xAA7FD4B3), topLeft = inset, size = Size(size.width - inset.x * 2, size.height - inset.y * 2.0f), style = Stroke(2f, pathEffect = dash))
                    drawCircle(Color(0xAAE6C77E), radius = size.width * 0.06f, center = Offset(size.width / 2, size.height * 0.035f + size.width * 0.035f), style = Stroke(2f, pathEffect = dash))
                    drawLine(Color(0xAAE6C77E), Offset(size.width * 0.3f, size.height * 0.975f), Offset(size.width * 0.7f, size.height * 0.975f), 3f)
                }
            }
        }
        if (showLabel) {
            Text(
                stringResource(if (aod) R.string.preview_label_aod else R.string.preview_label),
                color = Color.White,
                fontFamily = Manrope,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = w * 0.05f)
                    .clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Mirrors [app.noor.platform.wallpaper.ReminderOverlayRenderer]'s rules: text is never truncated;
 * very long items drop Arabic first, then show only the reference.
 */
@Composable
private fun PreviewReminder(c: ReligiousContent, translation: ContentLanguage, showArabic: Boolean, uiLang: String, w: Float, aod: Boolean, hijri: String?) {
    val t = c.translation(translation)?.text?.takeIf { translation != ContentLanguage.ARABIC }
    val total = (if (showArabic) c.arabicForDisplay.length else 0) + (t?.length ?: 0)
    val includeArabic = showArabic && total < 380
    val includeTranslation = t != null && t.length < 420
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape((w * 0.06f).dp)).background(Color(if (aod) 0x00000000L else 0x8C000000L))
            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape((w * 0.06f).dp)).padding((w * 0.045f).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((w * 0.02f).dp),
    ) {
        if (hijri != null) {
            Text(hijri, color = NoorPalette.Gold300, fontFamily = Manrope, fontSize = (w * 0.032f).sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
        if (includeArabic) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    c.arabicForDisplay,
                    color = Color.White,
                    fontFamily = if (c.type == ContentType.QURAN) app.noor.ui.theme.ScriptStyles.quran.fontFamily else app.noor.ui.theme.ScriptStyles.arabic.fontFamily,
                    fontSize = (w * 0.05f).sp,
                    lineHeight = (w * 0.05f * 1.9f).sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (includeTranslation && t != null) {
            val urdu = translation == ContentLanguage.URDU
            CompositionLocalProvider(LocalLayoutDirection provides if (urdu) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Text(
                    t,
                    color = Color.White.copy(alpha = 0.92f),
                    fontFamily = if (urdu) app.noor.ui.theme.ScriptStyles.urdu.fontFamily else app.noor.ui.theme.ScriptStyles.english.fontFamily,
                    fontSize = (w * if (urdu) 0.04f else 0.038f).sp,
                    lineHeight = (w * if (urdu) 0.04f * 2.2f else 0.038f * 1.5f).sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Text(referenceText(c, uiLang), color = NoorPalette.Gold300, fontFamily = Manrope, fontSize = (w * 0.032f).sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
