package app.noor.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.noor.domain.model.ThemeMode

object NoorPalette {
    // Ink (dark) surfaces
    val Ink950 = Color(0xFF050B0A)
    val Ink900 = Color(0xFF0A1412)
    val Ink850 = Color(0xFF0E1B18)
    val Ink800 = Color(0xFF13241F)
    val Ink700 = Color(0xFF1B3029)
    val Ink600 = Color(0xFF284239)
    // Ivory (light) surfaces
    val Ivory50 = Color(0xFFFBF8F1)
    val Ivory100 = Color(0xFFF5EFE2)
    val Ivory200 = Color(0xFFEDE4D1)
    val Ivory300 = Color(0xFFDFD2B8)
    // Accents
    val Emerald300 = Color(0xFF7FD4B3)
    val Emerald400 = Color(0xFF4FB894)
    val Emerald500 = Color(0xFF2E9A76)
    val Emerald700 = Color(0xFF17604A)
    val Emerald900 = Color(0xFF0B3528)
    val Gold200 = Color(0xFFF3DFAE)
    val Gold300 = Color(0xFFE6C77E)
    val Gold400 = Color(0xFFD4AE5C)
    val Gold600 = Color(0xFF9C7A2E)
    // Semantic (accessible)
    val Success = Color(0xFF3FB57F)
    val Warning = Color(0xFFE8A23A)
    val Error = Color(0xFFE5625A)

    /** User-selectable clock colours (index stored in preferences). */
    val clockColors = listOf(
        Color(0xFFFFFFFF), Gold300, Emerald300, Color(0xFFBFE0FF), Color(0xFFF7D9B0), Color(0xFFF3C6D3), Color(0xFFE3E8EF), Color(0xFF111111),
    )
}

@Immutable
data class NoorExtendedColors(
    val gold: Color,
    val goldMuted: Color,
    val emerald: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val subtleText: Color,
    val scrim: Color,
    val pattern: Color,
    val success: Color,
    val warning: Color,
)

val LocalNoorColors = staticCompositionLocalOf {
    NoorExtendedColors(
        NoorPalette.Gold300, NoorPalette.Gold600, NoorPalette.Emerald400, NoorPalette.Ink850, NoorPalette.Ink700,
        Color(0xB3FFFFFF), Color(0x99000000), Color(0x14E6C77E), NoorPalette.Success, NoorPalette.Warning,
    )
}

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = NoorPalette.Emerald400,
    onPrimary = NoorPalette.Ink950,
    primaryContainer = NoorPalette.Emerald900,
    onPrimaryContainer = NoorPalette.Emerald300,
    secondary = NoorPalette.Gold300,
    onSecondary = NoorPalette.Ink950,
    secondaryContainer = Color(0xFF3A2F14),
    onSecondaryContainer = NoorPalette.Gold200,
    tertiary = Color(0xFFBFE0FF),
    background = NoorPalette.Ink900,
    onBackground = Color(0xFFEDEFEA),
    surface = NoorPalette.Ink900,
    onSurface = Color(0xFFEDEFEA),
    surfaceVariant = NoorPalette.Ink800,
    onSurfaceVariant = Color(0xFFB7C2BC),
    surfaceContainerLowest = NoorPalette.Ink950,
    surfaceContainerLow = NoorPalette.Ink850,
    surfaceContainer = NoorPalette.Ink800,
    surfaceContainerHigh = NoorPalette.Ink700,
    surfaceContainerHighest = NoorPalette.Ink600,
    outline = Color(0xFF3E5A50),
    outlineVariant = Color(0xFF263B34),
    error = NoorPalette.Error,
    onError = Color.Black,
)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = NoorPalette.Emerald700,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDD),
    onPrimaryContainer = NoorPalette.Emerald900,
    secondary = NoorPalette.Gold600,
    onSecondary = Color.White,
    secondaryContainer = NoorPalette.Gold200,
    onSecondaryContainer = Color(0xFF3A2F14),
    tertiary = Color(0xFF2B5C8A),
    background = NoorPalette.Ivory50,
    onBackground = Color(0xFF16201C),
    surface = NoorPalette.Ivory50,
    onSurface = Color(0xFF16201C),
    surfaceVariant = NoorPalette.Ivory100,
    onSurfaceVariant = Color(0xFF4C5A54),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = NoorPalette.Ivory100,
    surfaceContainer = NoorPalette.Ivory200,
    surfaceContainerHigh = NoorPalette.Ivory300,
    surfaceContainerHighest = Color(0xFFD3C4A6),
    outline = Color(0xFFB4A88F),
    outlineVariant = Color(0xFFDCD0B6),
    error = Color(0xFFB3261E),
)

val NoorShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun NoorTheme(themeMode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val scheme = if (dark) DarkScheme else LightScheme
    val extended = if (dark) {
        NoorExtendedColors(
            gold = NoorPalette.Gold300, goldMuted = NoorPalette.Gold600, emerald = NoorPalette.Emerald400,
            cardSurface = Color(0xCC10201B), cardBorder = Color(0x26E6C77E), subtleText = Color(0xB3E9EEEA),
            scrim = Color(0x99000000), pattern = Color(0x12E6C77E), success = NoorPalette.Success, warning = NoorPalette.Warning,
        )
    } else {
        NoorExtendedColors(
            gold = NoorPalette.Gold600, goldMuted = NoorPalette.Gold400, emerald = NoorPalette.Emerald700,
            cardSurface = Color(0xE6FFFFFF), cardBorder = Color(0x339C7A2E), subtleText = Color(0xB316201C),
            scrim = Color(0x66000000), pattern = Color(0x149C7A2E), success = Color(0xFF1E7F52), warning = Color(0xFF9A5B00),
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
        }
    }
    CompositionLocalProvider(LocalNoorColors provides extended) {
        MaterialTheme(colorScheme = scheme, typography = NoorTypography, shapes = NoorShapes, content = content)
    }
}

object Noor {
    val colors: NoorExtendedColors @Composable get() = LocalNoorColors.current
}
