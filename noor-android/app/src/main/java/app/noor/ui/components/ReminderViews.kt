package app.noor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.noor.R
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReligiousContent
import app.noor.ui.theme.Noor
import app.noor.ui.theme.ScriptStyles
import app.noor.ui.util.TimeFmt

/** Localized reference line shown near every quote (07 §7 "Always show source reference near the quote"). */
@Composable
fun referenceText(c: ReligiousContent, uiLang: String): String = when (c.type) {
    ContentType.QURAN -> {
        val q = c.quran
        val ref = TimeFmt.digits(c.referenceKey, uiLang)
        if (q == null) ref
        else if (uiLang == "en") stringResource(R.string.ref_quran, q.surahNameEnglish, ref)
        else stringResource(R.string.ref_quran, q.surahNameArabic, ref)
    }
    ContentType.HADITH -> {
        val h = c.hadith
        val attribution = if (uiLang == "en") h?.attributionEn else h?.attributionUr ?: h?.attributionEn
        attribution ?: c.referenceKey
    }
}

@Composable
fun gradeText(c: ReligiousContent, uiLang: String): String? {
    val h = c.hadith ?: return null
    return if (uiLang == "en") h.gradeEn else h.gradeUr ?: h.gradeEn
}

/** Arabic source + chosen translation, with correct direction and shaping for each script. */
@Composable
fun ReminderText(
    content: ReligiousContent,
    translation: ContentLanguage,
    showArabic: Boolean,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface,
    center: Boolean = true,
    maxTranslationLines: Int = Int.MAX_VALUE,
) {
    val align = if (center) TextAlign.Center else TextAlign.Start
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        if (showArabic || translation == ContentLanguage.ARABIC) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    content.basmalaHeader?.let {
                        Text(it, style = ScriptStyles.quran.copy(fontSize = ScriptStyles.quran.fontSize * 0.72f), color = Noor.colors.gold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                    }
                    val style: TextStyle = when {
                        content.type == ContentType.QURAN && large -> ScriptStyles.quranLarge
                        content.type == ContentType.QURAN -> ScriptStyles.quran
                        else -> ScriptStyles.arabic
                    }
                    Text(
                        content.arabicForDisplay,
                        style = style,
                        color = color,
                        textAlign = if (center) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = content.arabicForDisplay },
                    )
                }
            }
        }
        val t = content.translation(translation)
        if (t != null && translation != ContentLanguage.ARABIC) {
            if (translation == ContentLanguage.URDU) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        t.text,
                        style = if (large) ScriptStyles.urduLarge else ScriptStyles.urdu,
                        color = color.copy(alpha = 0.92f),
                        textAlign = align,
                        maxLines = maxTranslationLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Text(
                    t.text,
                    style = (if (large) ScriptStyles.englishLarge else ScriptStyles.english).copy(textDirection = TextDirection.Ltr),
                    color = color.copy(alpha = 0.9f),
                    textAlign = align,
                    maxLines = maxTranslationLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun ReferenceRow(content: ReligiousContent, uiLang: String, modifier: Modifier = Modifier, showBadge: Boolean = true) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (content.type == ContentType.QURAN) Icons.Rounded.AutoStories else Icons.Rounded.FormatQuote,
            contentDescription = stringResource(if (content.type == ContentType.QURAN) R.string.type_quran else R.string.type_hadith),
            tint = Noor.colors.gold,
            modifier = Modifier.size(18.dp),
        )
        Text(
            referenceText(content, uiLang),
            style = MaterialTheme.typography.labelLarge,
            color = Noor.colors.gold,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (showBadge) ReviewBadge(content.reviewStatus)
    }
}

/** Library list card: reference visible on card (S09). */
@Composable
fun ReminderListCard(
    content: ReligiousContent,
    isFavourite: Boolean,
    translation: ContentLanguage,
    showArabic: Boolean,
    uiLang: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier.fillMaxWidth(), onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        ReferenceRow(content, uiLang)
        Spacer(Modifier.height(14.dp))
        ReminderText(content, translation, showArabic, center = false)
        if (isFavourite || content.type == ContentType.HADITH) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Noor.colors.cardBorder)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                gradeText(content, uiLang)?.let {
                    Pill(stringResource(R.string.grade_label, it), container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.weight(1f))
                if (isFavourite) {
                    Icon(Icons.Rounded.Favorite, stringResource(R.string.cd_favourited), tint = Noor.colors.gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                }
            }
        }
    }
}
