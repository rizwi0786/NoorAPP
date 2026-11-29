package app.noor.feature.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.noor.R
import app.noor.ui.components.GlassCard
import app.noor.ui.theme.FontScript
import app.noor.ui.theme.Noor
import app.noor.ui.theme.QuoteFont
import app.noor.ui.theme.QuoteFontPrefs
import app.noor.ui.theme.QuoteTextSize
import app.noor.ui.theme.QuoteTypefaces

private const val SAMPLE_AR = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"
private const val SAMPLE_UR = "اللہ کے نام سے شروع"
private const val SAMPLE_EN = "In the name of God"

/** Per-language font pickers (live samples) + text size. */
@Composable
fun QuoteFontPicker(prefs: QuoteFontPrefs, onChange: (QuoteFontPrefs) -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 14.dp)) {
        Text(
            stringResource(R.string.quote_fonts_desc),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        FontRow(R.string.quote_font_arabic, FontScript.ARABIC, prefs.arabic, SAMPLE_AR, rtl = true) { onChange(prefs.copy(arabic = it)) }
        FontRow(R.string.quote_font_urdu, FontScript.URDU, prefs.urdu, SAMPLE_UR, rtl = true) { onChange(prefs.copy(urdu = it)) }
        FontRow(R.string.quote_font_english, FontScript.ENGLISH, prefs.english, SAMPLE_EN, rtl = false) { onChange(prefs.copy(english = it)) }

        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.quote_text_size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp))
        Spacer(Modifier.height(6.dp))
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(QuoteTextSize.SMALL to R.string.size_small, QuoteTextSize.MEDIUM to R.string.size_medium, QuoteTextSize.LARGE to R.string.size_large).forEach { (s, res) ->
                FilterChip(prefs.size == s, { onChange(prefs.copy(size = s)) }, { Text(stringResource(res)) })
            }
        }
    }
}

@Composable
private fun FontRow(title: Int, script: FontScript, selected: QuoteFont, sample: String, rtl: Boolean, onPick: (QuoteFont) -> Unit) {
    Spacer(Modifier.height(14.dp))
    Text(stringResource(title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp))
    Spacer(Modifier.height(8.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(QuoteFont.forScript(script), key = { it.name }) { f ->
            val isSel = f == selected
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.width(132.dp).clip(shape)
                    .background(if (isSel) Noor.colors.gold.copy(alpha = 0.12f) else Noor.colors.cardSurface)
                    .border(if (isSel) 2.dp else 1.dp, if (isSel) Noor.colors.gold else Noor.colors.cardBorder, shape)
                    .clickable(role = Role.RadioButton) { onPick(f) }
                    .semantics { this.selected = isSel; contentDescription = f.displayName }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Text(
                            sample,
                            fontFamily = QuoteTypefaces.family(f),
                            fontSize = (if (script == FontScript.ENGLISH) 17f else 19f * f.sizeAdj).sp,
                            lineHeight = (if (script == FontScript.ENGLISH) 20f else 34f).sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(f.displayName, style = MaterialTheme.typography.labelMedium, color = if (isSel) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                if (!f.quranSafe) {
                    Text(stringResource(R.string.quote_font_hadith_only), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}
