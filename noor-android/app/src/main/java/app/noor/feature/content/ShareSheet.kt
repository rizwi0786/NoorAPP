package app.noor.feature.content

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.noor.R
import app.noor.domain.model.ContentLanguage
import app.noor.domain.model.ContentSource
import app.noor.domain.model.ContentType
import app.noor.domain.model.ReligiousContent
import app.noor.domain.model.Wallpaper
import app.noor.platform.share.ShareCard
import app.noor.platform.share.ShareCardRenderer
import app.noor.platform.share.ShareFormat
import app.noor.platform.share.ShareStyle
import app.noor.ui.components.SegmentedChoice
import app.noor.ui.components.gradeText
import app.noor.ui.components.referenceText
import app.noor.ui.theme.Noor
import app.noor.ui.theme.QuoteFont
import app.noor.ui.theme.QuoteFontPrefs
import app.noor.ui.theme.QuoteTypefaces
import app.noor.ui.util.currentLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Share a verse or hadith as a designed image (or as plain text): a live preview, five looks,
 * three shapes, and Arabic / translation on or off. The text on the image is the stored text,
 * verbatim, with its reference and sources.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(
    content: ReligiousContent,
    translation: ContentLanguage,
    sources: List<ContentSource>,
    fonts: QuoteFontPrefs,
    wallpaper: Wallpaper?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("noor_share", Context.MODE_PRIVATE) }
    var style by remember { mutableStateOf(prefs.enumOr("style", ShareStyle.EMERALD)) }
    var format by remember { mutableStateOf(prefs.enumOr("format", ShareFormat.POST)) }
    var showArabic by remember { mutableStateOf(true) }
    var tl by remember { mutableStateOf(if (translation == ContentLanguage.ARABIC) ContentLanguage.ENGLISH else translation) }
    var showTranslation by remember { mutableStateOf(content.translation(tl) != null) }
    val hasTranslation = content.translation(tl) != null

    val card = shareCard(content, if (showArabic) true else !showTranslation || !hasTranslation, if (showTranslation && hasTranslation) tl else null, sources, fonts)
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(card, style, format, wallpaper) {
        preview = withContext(Dispatchers.Default) { ShareCardRenderer.render(card, style, format, 540, wallpaper) }
    }
    val saved = stringResource(R.string.share_saved)
    val failed = stringResource(R.string.share_failed)
    val plainText = shareText(content, if (showTranslation && hasTranslation) tl else null, card.reference, card.credit)

    fun keep(key: String, value: Enum<*>) = prefs.edit().putString(key, value.name).apply()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.share_title), style = MaterialTheme.typography.titleLarge)

            // The image as it will be shared.
            Box(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 400.dp), contentAlignment = Alignment.Center) {
                val bmp = preview
                if (bmp == null) {
                    CircularProgressIndicator(color = Noor.colors.gold, strokeWidth = 2.dp)
                } else {
                    Image(
                        bmp.asImageBitmap(), stringResource(R.string.share_preview_cd),
                        Modifier.aspectRatio(bmp.width.toFloat() / bmp.height).shadow(10.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)),
                    )
                }
            }

            Text(stringResource(R.string.share_style), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ShareStyle.entries.forEach { s ->
                    StyleSwatch(s, selected = style == s) { style = s; keep("style", s) }
                }
            }

            Text(stringResource(R.string.share_shape), style = MaterialTheme.typography.titleSmall)
            SegmentedChoice(
                ShareFormat.entries, format,
                label = { stringResource(when (it) { ShareFormat.POST -> R.string.share_shape_post; ShareFormat.SQUARE -> R.string.share_shape_square; ShareFormat.STORY -> R.string.share_shape_story }) },
                onSelect = { format = it; keep("format", it) },
            )

            Text(stringResource(R.string.share_show), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // At least one of Arabic / translation stays on.
                FilterChip(selected = showArabic, onClick = { if (!showArabic || (showTranslation && hasTranslation)) showArabic = !showArabic }, label = { Text(stringResource(R.string.share_arabic)) })
                listOf(ContentLanguage.ENGLISH, ContentLanguage.URDU).filter { content.translation(it) != null }.forEach { l ->
                    val on = showTranslation && tl == l
                    FilterChip(
                        selected = on,
                        onClick = {
                            if (on) { if (showArabic) showTranslation = false } else { tl = l; showTranslation = true }
                        },
                        label = { Text(stringResource(if (l == ContentLanguage.ENGLISH) R.string.lang_english else R.string.lang_urdu)) },
                    )
                }
            }

            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    scope.launch {
                        val ok = runCatching { shareImage(context, content.id, card, style, format, wallpaper, card.reference) }.isSuccess
                        busy = false
                        if (ok) onDismiss() else Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Noor.colors.gold, contentColor = Color(0xFF1A1405)),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color(0xFF1A1405), strokeWidth = 2.dp)
                else { Icon(Icons.Rounded.Image, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.share_image)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, plainText) }
                        context.startActivity(Intent.createChooser(send, null)); onDismiss()
                    },
                    modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                ) { Icon(Icons.AutoMirrored.Rounded.Notes, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.share_as_text), maxLines = 1) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ok = runCatching { saveImage(context, content.id, card, style, format, wallpaper) }.isSuccess
                                Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                    ) { Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.share_save), maxLines = 1) }
                }
            }
        }
    }
}

/** A small picture of each look: its colours and gold, or the wallpaper icon. */
@Composable
private fun StyleSwatch(s: ShareStyle, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(s.label())
    Column(
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val (top, bottom, accent) = when (s) {
            ShareStyle.EMERALD -> Triple(0xFF03201A, 0xFF0B4234, 0xFFE3C27A)
            ShareStyle.MIDNIGHT -> Triple(0xFF060A18, 0xFF17204A, 0xFFE8C77E)
            ShareStyle.PARCHMENT -> Triple(0xFFFBF5E8, 0xFFEBDCBF, 0xFF94701F)
            ShareStyle.BLACK -> Triple(0xFF000000, 0xFF000000, 0xFFD8B25E)
            ShareStyle.WALLPAPER -> Triple(0xFF2F6B6A, 0xFF3D2466, 0xFFFFFFFF)
        }
        Box(
            Modifier.size(54.dp).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(top), Color(bottom))))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Noor.colors.gold else Noor.colors.cardBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                selected -> Icon(Icons.Rounded.Check, null, tint = Color(accent), modifier = Modifier.size(24.dp))
                s == ShareStyle.WALLPAPER -> Icon(Icons.Rounded.Wallpaper, null, tint = Color(accent), modifier = Modifier.size(22.dp))
                else -> Box(Modifier.size(14.dp).clip(CircleShape).background(Color(accent)))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, color = if (selected) Noor.colors.gold else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun ShareStyle.label() = when (this) {
    ShareStyle.EMERALD -> R.string.share_style_emerald
    ShareStyle.MIDNIGHT -> R.string.share_style_midnight
    ShareStyle.PARCHMENT -> R.string.share_style_parchment
    ShareStyle.BLACK -> R.string.share_style_black
    ShareStyle.WALLPAPER -> R.string.share_style_wallpaper
}

/** What goes on the image: the stored text verbatim, its reference, grade (hadith) and sources. */
@Composable
internal fun shareCard(c: ReligiousContent, arabic: Boolean, translation: ContentLanguage?, sources: List<ContentSource>, fonts: QuoteFontPrefs): ShareCard {
    val context = LocalContext.current
    val lang = currentLanguage()
    val reference = referenceText(c, lang)
    val gradeLabel = stringResource(R.string.detail_grade)
    val grade = gradeText(c, lang)?.let { "$gradeLabel: $it" }
    val kicker = stringResource(if (c.type == ContentType.QURAN) R.string.share_kicker_quran else R.string.share_kicker_hadith)
    val byId = sources.associateBy { it.id }
    val t = translation?.let { c.translation(it) }
    val credit = listOfNotNull(
        byId[if (c.type == ContentType.QURAN) "tanzil-uthmani" else "hadeethenc"]?.name ?: if (c.type == ContentType.QURAN) "Tanzil.net" else "HadeethEnc.com",
        t?.let { byId[it.sourceId]?.name },
    ).distinct().joinToString("  ·  ")
    return remember(c.id, arabic, translation, sources, fonts, lang) {
        val urdu = translation == ContentLanguage.URDU
        val tFont = if (urdu) fonts.urdu else fonts.english
        val aFont = if (c.type == ContentType.QURAN) fonts.quran else fonts.hadith
        fun res(id: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull()
        ShareCard(
            kicker = if (lang == "en") kicker.uppercase() else kicker,
            heading = c.quran?.surahNameArabic,
            basmala = if (arabic) c.basmalaHeader else null,
            arabic = if (arabic) c.arabicForDisplay else null,
            arabicFace = QuoteTypefaces.typeface(context, aFont),
            translation = t?.text,
            translationFace = QuoteTypefaces.typeface(context, tFont),
            translationRtl = urdu,
            translationLineSpacing = when {
                tFont == QuoteFont.NASTALIQ || tFont == QuoteFont.GULZAR -> 1.4f
                urdu -> 1.35f
                else -> 1.3f
            },
            reference = reference,
            grade = grade,
            credit = credit,
            rtlLabels = lang != "en",
            labelFace = res(if (lang == "en") R.font.poppins else R.font.noto_naskh_arabic),
            headingFace = res(R.font.amiri_regular),
        )
    }
}

/** The plain-text share: verbatim text, reference and sources. */
private fun shareText(c: ReligiousContent, translation: ContentLanguage?, reference: String, credit: String) = buildString {
    appendLine(c.arabicForDisplay)
    translation?.let { c.translation(it) }?.let { appendLine(); appendLine(it.text) }
    appendLine(); append("— ").append(reference)
    appendLine(); append(credit)
}

private suspend fun renderFull(card: ShareCard, style: ShareStyle, format: ShareFormat, wallpaper: Wallpaper?): Bitmap =
    withContext(Dispatchers.Default) { ShareCardRenderer.render(card, style, format, format.width, wallpaper) }

private fun fileName(id: String) = "NOOR-" + id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".png"

private suspend fun shareImage(context: Context, id: String, card: ShareCard, style: ShareStyle, format: ShareFormat, wallpaper: Wallpaper?, caption: String) {
    val bmp = renderFull(card, style, format, wallpaper)
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only the latest image is kept
        val file = File(dir, fileName(id))
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, caption)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}

/** Saves to Pictures/NOOR (Android 10+, no storage permission needed). */
private suspend fun saveImage(context: Context, id: String, card: ShareCard, style: ShareStyle, format: ShareFormat, wallpaper: Wallpaper?) {
    val bmp = renderFull(card, style, format, wallpaper)
    withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(id).removeSuffix(".png") + "-" + System.currentTimeMillis() / 1000 + ".png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NOOR")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            resolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null); throw e
        } finally {
            bmp.recycle()
        }
    }
}

private inline fun <reified T : Enum<T>> android.content.SharedPreferences.enumOr(key: String, default: T): T =
    getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
