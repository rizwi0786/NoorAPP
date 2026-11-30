package app.noor.feature.names

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.noor.R
import app.noor.domain.names.AllahName
import app.noor.domain.names.AsmaUlHusna
import app.noor.ui.components.GlassCard
import app.noor.ui.components.NoorTopBar
import app.noor.ui.theme.Noor
import app.noor.ui.theme.QuoteFont
import app.noor.ui.theme.QuoteTypefaces
import java.time.LocalDate

/** Meaning language follows the app language ("ar" shows the name only). */
@Composable
private fun uiLang(): String = when (LocalConfiguration.current.locales[0].language) {
    "ar" -> "ar"
    "ur" -> "ur"
    else -> "en"
}

@Composable
private fun MeaningText(text: String, modifier: Modifier = Modifier, size: Int = 13, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val urdu = text.any { it.code in 0x0600..0x06FF }
    Text(
        text, modifier = modifier, color = color, textAlign = TextAlign.Center,
        fontFamily = if (urdu) QuoteTypefaces.family(QuoteFont.NASTALIQ) else null,
        fontSize = (if (urdu) size + 1 else size).sp, lineHeight = (if (urdu) size * 2.1f else size * 1.35f).sp,
        style = TextStyle(textDirection = if (urdu) TextDirection.Rtl else TextDirection.Ltr),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NamesScreen(onBack: () -> Unit) {
    val lang = uiLang()
    var query by rememberSaveable { mutableStateOf("") }
    val list = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) AsmaUlHusna.all
        else AsmaUlHusna.all.filter { n ->
            listOf(n.transliteration, n.english, n.urdu, n.arabic, n.number.toString()).any { it.lowercase().contains(q) } ||
                stripMarks(n.arabic).contains(stripMarks(q))
        }
    }
    Scaffold(containerColor = Color.Transparent, topBar = { NoorTopBar(stringResource(R.string.names_title), onBack) }) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp),
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        HADITH_AR, color = Noor.colors.gold, fontFamily = QuoteTypefaces.family(QuoteFont.AMIRI_QURAN), fontSize = 19.sp, lineHeight = 36.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), style = TextStyle(textDirection = TextDirection.Rtl),
                    )
                    if (lang != "ar") {
                        Spacer(Modifier.height(6.dp))
                        MeaningText(stringResource(R.string.names_hadith), Modifier.fillMaxWidth(), size = 14, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.names_source), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text(stringResource(R.string.names_search)) },
                    shape = RoundedCornerShape(16.dp),
                )
            }
            items(list, key = { it.number }) { n -> NameCard(n, lang) }
        }
    }
}

@Composable
private fun NameCard(n: AllahName, lang: String) {
    GlassCard(Modifier.fillMaxWidth().heightIn(min = 150.dp), contentPadding = PaddingValues(12.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(app.noor.domain.model.Numerals.apply(n.number.toString(), app.noor.domain.model.ClockNumerals.LOCALE, lang), style = MaterialTheme.typography.labelSmall, color = Noor.colors.gold.copy(alpha = 0.7f))
            Text(
                n.arabic, color = Noor.colors.gold, fontFamily = QuoteTypefaces.family(QuoteFont.AMIRI_QURAN),
                fontSize = if (n.arabic.length > 14) 20.sp else 28.sp, lineHeight = 48.sp, textAlign = TextAlign.Center,
                style = TextStyle(textDirection = TextDirection.Rtl),
            )
            Text(n.transliteration, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            n.meaning(lang)?.let { MeaningText(it, Modifier.padding(top = 2.dp)) }
        }
    }
}

/** "Name of Allah for today" card for the Home screen. */
@Composable
fun NameOfTheDayCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val lang = uiLang()
    val n = remember { AsmaUlHusna.forEpochDay(LocalDate.now().toEpochDay()) }
    GlassCard(modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.names_today).uppercase(), style = MaterialTheme.typography.labelMedium, color = Noor.colors.gold)
                Spacer(Modifier.height(4.dp))
                Text(n.transliteration, style = MaterialTheme.typography.titleMedium)
                n.meaning(lang)?.let {
                    val urdu = it.any { ch -> ch.code in 0x0600..0x06FF }
                    Text(
                        it, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = if (urdu) QuoteTypefaces.family(QuoteFont.NASTALIQ) else null,
                        fontSize = 14.sp, lineHeight = if (urdu) 30.sp else 19.sp,
                    )
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.names_all), style = MaterialTheme.typography.labelLarge, color = Noor.colors.gold)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Noor.colors.gold, modifier = Modifier.padding(start = 4.dp).height(16.dp))
                }
            }
            Text(
                n.arabic, color = Noor.colors.gold, fontFamily = QuoteTypefaces.family(QuoteFont.AMIRI_QURAN),
                fontSize = if (n.arabic.length > 14) 22.sp else 34.sp, lineHeight = 56.sp,
                style = TextStyle(textDirection = TextDirection.Rtl), modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

private fun stripMarks(s: String) = s.filterNot { it.code in 0x064B..0x065F || it.code == 0x0670 || it.code == 0x0640 }

private const val HADITH_AR = "إِنَّ لِلَّهِ تِسْعَةً وَتِسْعِينَ اسْمًا، مِائَةً إِلَّا وَاحِدًا، مَنْ أَحْصَاهَا دَخَلَ الْجَنَّةَ"
