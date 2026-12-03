package app.noor.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * A size that follows the user's font-size setting only up to [maxScale] (e.g. 1.3×). For short
 * chrome labels — bottom-bar tabs, chips — where the icon carries the meaning and unlimited growth
 * would break the layout. Body text must keep scaling fully; never use this for content.
 */
@Composable
fun cappedSp(base: TextUnit, maxScale: Float = 1.3f): TextUnit {
    val scale = LocalDensity.current.fontScale
    return if (scale <= maxScale) base else (base.value * maxScale / scale).sp
}

/**
 * Single-line text that never wraps mid-word: if it does not fit the width it shrinks step by step
 * down to [minScale] of its size, and only then ellipsizes. The text is hidden until it fits, so
 * there is no visible jump. [onFit] reports whether it fitted without ellipsis.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    minScale: Float = 0.75f,
    onFit: (Boolean) -> Unit = {},
) {
    var factor by remember(text, style) { mutableFloatStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    val size = if (style.fontSize == TextUnit.Unspecified) 12.sp else style.fontSize
    Text(
        text,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        color = color,
        style = style.copy(fontSize = size * factor, letterSpacing = if (factor < 1f) 0.sp else style.letterSpacing),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && factor > minScale) {
                factor = (factor - 0.05f).coerceAtLeast(minScale)
            } else {
                ready = true
                onFit(!r.hasVisualOverflow)
            }
        },
    )
}
