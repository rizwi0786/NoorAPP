package app.noor.feature.content

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.noor.R
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentSource
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReligiousContent
import app.noor.ui.components.EmptyState
import app.noor.ui.components.GlassCard
import app.noor.ui.components.InfoNote
import app.noor.ui.components.LoadingState
import app.noor.ui.components.NoorTopBar
import app.noor.ui.components.ReferenceRow
import app.noor.ui.components.ReminderText
import app.noor.ui.components.SectionHeader
import app.noor.ui.components.referenceText
import app.noor.ui.theme.Noor
import app.noor.ui.util.contentCategoryLabel
import app.noor.ui.util.currentLanguage
import app.noor.ui.util.label
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDetailScreen(onBack: () -> Unit, vm: ReminderDetailViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var reporting by rememberSaveable { mutableStateOf(false) }
    // Show both translations in detail so readers can compare against the source.
    var detailTranslation by rememberSaveable { mutableStateOf<ContentLanguage?>(null) }

    val entry = state.item
    val shownNow = stringResource(R.string.detail_shown_now)
    val reported = stringResource(R.string.report_thanks)

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            NoorTopBar(
                title = stringResource(if (entry?.content?.type == ContentType.HADITH) R.string.type_hadith else R.string.type_quran),
                onBack = onBack,
                actions = {
                    if (entry != null) {
                        IconButton(onClick = { vm.toggleFavourite() }) {
                            Icon(
                                if (entry.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                stringResource(if (entry.isFavourite) R.string.cd_unfavourite else R.string.cd_favourite),
                                tint = if (entry.isFavourite) Noor.colors.gold else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        val refLabel = referenceText(entry.content, lang)
                        IconButton(onClick = { share(context, entry.content, state.prefs.translationLanguage, refLabel) }) {
                            Icon(Icons.Rounded.Share, stringResource(R.string.cd_share))
                        }
                    }
                },
            )
        },
    ) { pad ->
        when {
            state.loading -> LoadingState(Modifier.padding(pad))
            entry == null -> EmptyState(stringResource(R.string.detail_missing_title), stringResource(R.string.detail_missing_body), Modifier.padding(pad))
            else -> {
                val c = entry.content
                val tl = detailTranslation ?: state.prefs.translationLanguage
                LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(22.dp)) {
                            ReferenceRow(c, lang)
                            Spacer(Modifier.height(18.dp))
                            ReminderText(c, tl, showArabic = true, large = true)
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(ContentLanguage.ENGLISH, ContentLanguage.URDU).forEach { l ->
                                androidx.compose.material3.FilterChip(
                                    selected = tl == l,
                                    onClick = { detailTranslation = l },
                                    label = { Text(stringResource(if (l == ContentLanguage.ENGLISH) R.string.lang_english else R.string.lang_urdu)) },
                                )
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(onClick = { vm.showNow(); scope.launch { snackbar.showSnackbar(shownNow) } }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.LockClock, null); Spacer(Modifier.padding(3.dp)); Text(stringResource(R.string.detail_show_now))
                            }
                            FilledTonalButton(onClick = { vm.toggleHidden() }, modifier = Modifier.weight(1f)) {
                                Icon(if (entry.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, null)
                                Spacer(Modifier.padding(3.dp))
                                Text(stringResource(if (entry.isHidden) R.string.detail_unhide else R.string.detail_hide))
                            }
                        }
                    }
                    if (c.type == ContentType.HADITH) {
                        val h = c.hadith
                        val explanation = if (tl == ContentLanguage.URDU) h?.explanationUr ?: h?.explanationEn else h?.explanationEn
                        if (!explanation.isNullOrBlank()) {
                            item { SectionHeader(stringResource(R.string.detail_explanation)) }
                            item {
                                GlassCard(Modifier.fillMaxWidth()) {
                                    Text(explanation, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.height(8.dp))
                                    Text(stringResource(R.string.detail_explanation_source), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    item { SectionHeader(stringResource(R.string.detail_source)) }
                    item { SourceTable(c, state.sources, lang, tl) }
                    item {
                        InfoNote(
                            stringResource(if (c.reviewStatus == app.noor.domain.model.ReviewStatus.VERIFIED) R.string.detail_verified_note else R.string.detail_pending_note),
                            tint = if (c.reviewStatus == app.noor.domain.model.ReviewStatus.VERIFIED) Noor.colors.success else Noor.colors.warning,
                        )
                    }
                    item {
                        TextButton(onClick = { reporting = true }) {
                            Icon(Icons.Rounded.Flag, null); Spacer(Modifier.padding(3.dp)); Text(stringResource(R.string.report_issue))
                        }
                    }
                }
            }
        }
    }

    if (reporting) {
        ReportDialog(
            onDismiss = { reporting = false },
            onSubmit = { reason, note ->
                vm.report(reason, note); reporting = false
                scope.launch { snackbar.showSnackbar(reported) }
            },
        )
    }
}

@Composable
private fun SourceTable(c: ReligiousContent, sources: List<ContentSource>, lang: String, tl: ContentLanguage) {
    val context = LocalContext.current
    val byId = sources.associateBy { it.id }
    val translation = c.translation(tl)
    val translationSource = translation?.let { byId[it.sourceId] }
    val arabicSource = byId[if (c.type == ContentType.QURAN) "tanzil-uthmani" else "hadeethenc"]
    GlassCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Row2(stringResource(R.string.detail_reference), referenceText(c, lang))
        c.quran?.let { q ->
            Row2(stringResource(R.string.detail_surah), "${q.surahNameArabic} · ${q.surahNameEnglish} (${q.surahMeaningEnglish})")
            Row2(stringResource(R.string.detail_ayah), "${q.surahNumber}:${q.ayahNumber}")
        }
        c.hadith?.let { h ->
            h.titleEn?.let { Row2(stringResource(R.string.detail_title), if (lang == "ur") h.titleUr ?: it else it) }
            Row2(stringResource(R.string.detail_narrated), (if (lang == "en") h.attributionEn else h.attributionUr ?: h.attributionEn) ?: "—")
            Row2(stringResource(R.string.detail_grade), (if (lang == "en") h.gradeEn else h.gradeUr ?: h.gradeEn) ?: "—")
            Row2(stringResource(R.string.detail_grading_authority), h.gradingAuthority ?: "—")
            Row2(stringResource(R.string.detail_hadeethenc_id), h.externalId)
            h.sourceVersion?.let { Row2(stringResource(R.string.detail_source_version), it) }
        }
        Row2(stringResource(R.string.detail_arabic_source), arabicSource?.name ?: "—")
        Row2(stringResource(R.string.detail_translation), translationSource?.name ?: "—")
        translationSource?.licenseName?.let { Row2(stringResource(R.string.detail_license), it) }
        contentCategoryLabel(c.categoryId)?.let { Row2(stringResource(R.string.detail_topic), stringResource(it) + " " + stringResource(R.string.detail_topic_note)) }
        Row2(stringResource(R.string.detail_review), stringResource(c.reviewStatus.label()) + (c.reviewedBy?.let { " · $it" } ?: ""))
        Row2(stringResource(R.string.detail_hash), c.contentHash.take(16) + "…")
        val url = c.hadith?.sourceUrl ?: c.quran?.let { "https://tanzil.net/#${it.surahNumber}:${it.ayahNumber}" }
        if (url != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null); Spacer(Modifier.padding(3.dp)); Text(stringResource(R.string.detail_open_source))
            }
        }
    }
}

@Composable
private fun Row2(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Noor.colors.gold)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
    HorizontalDivider(color = Noor.colors.cardBorder)
}

@Composable
private fun ReportDialog(onDismiss: () -> Unit, onSubmit: (String, String) -> Unit) {
    val reasons = listOf(
        "TEXT_MISMATCH" to R.string.report_text,
        "REFERENCE_WRONG" to R.string.report_reference,
        "TRANSLATION" to R.string.report_translation,
        "GRADE" to R.string.report_grade,
        "CONTEXT" to R.string.report_context,
        "OTHER" to R.string.report_other,
    )
    var reason by rememberSaveable { mutableStateOf(reasons.first().first) }
    var note by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Flag, null) },
        title = { Text(stringResource(R.string.report_issue)) },
        text = {
            Column {
                reasons.forEach { (key, res) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(reason == key, role = Role.RadioButton) { reason = key }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = reason == key, onClick = null)
                        Spacer(Modifier.padding(4.dp))
                        Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(note, { note = it.take(500) }, label = { Text(stringResource(R.string.report_note)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Text(stringResource(R.string.report_local_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(reason, note) }) { Text(stringResource(R.string.action_submit)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Shares the verbatim text with its reference and source attribution. */
private fun share(context: android.content.Context, c: ReligiousContent, tl: ContentLanguage, reference: String) {
    val translation = c.translation(tl)?.text
    val source = if (c.type == ContentType.QURAN) "Tanzil.net" else "HadeethEnc.com"
    val text = buildString {
        appendLine(c.arabicForDisplay)
        if (translation != null) { appendLine(); appendLine(translation) }
        appendLine(); append("— ").append(reference).append(" · ").append(source)
    }
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, null))
}
