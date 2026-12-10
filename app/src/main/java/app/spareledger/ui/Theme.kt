package app.spareledger.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val spareLight = lightColorScheme(
    primary = Color(0xFF315E48),
    onPrimary = Color(0xFFFFFDF6),
    primaryContainer = Color(0xFFDDEADC),
    onPrimaryContainer = Color(0xFF20402E),
    secondary = Color(0xFF4A625E),
    secondaryContainer = Color(0xFFE1ECE8),
    onSecondaryContainer = Color(0xFF254842),
    tertiary = Color(0xFF825330),
    tertiaryContainer = Color(0xFFF3E7D8),
    onTertiaryContainer = Color(0xFF663D22),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF131D2E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF131D2E),
    surfaceVariant = Color(0xFFE9EEF6),
    onSurfaceVariant = Color(0xFF4D5D74),
    surfaceContainer = Color(0xFFEAF0F8),
    surfaceContainerHigh = Color(0xFFE4EBF5),
    outline = Color(0xFF68798E),
    outlineVariant = Color(0xFFD8E0ED),
    error = Color(0xFFAB2740),
    errorContainer = Color(0xFFFBE5EB),
    onErrorContainer = Color(0xFF812438),
)

private val spareDark = darkColorScheme(
    primary = Color(0xFFB5D7BD),
    onPrimary = Color(0xFF193324),
    primaryContainer = Color(0xFF2D4737),
    onPrimaryContainer = Color(0xFFD8ECDD),
    secondary = Color(0xFFAFCDC5),
    secondaryContainer = Color(0xFF2B413C),
    onSecondaryContainer = Color(0xFFD3E8E2),
    tertiary = Color(0xFFE9BE98),
    tertiaryContainer = Color(0xFF47382C),
    onTertiaryContainer = Color(0xFFF4D7BB),
    background = Color(0xFF10151F),
    onBackground = Color(0xFFF0F4FC),
    surface = Color(0xFF181F2C),
    onSurface = Color(0xFFF0F4FC),
    surfaceVariant = Color(0xFF243044),
    onSurfaceVariant = Color(0xFFB3C0D2),
    surfaceContainer = Color(0xFF1D2737),
    surfaceContainerHigh = Color(0xFF253247),
    outline = Color(0xFF8D9BB0),
    outlineVariant = Color(0xFF34435B),
    error = Color(0xFFFFB1C0),
    errorContainer = Color(0xFF542A3A),
    onErrorContainer = Color(0xFFFFD9E2),
)

internal data class HeroColors(val start: Color, val end: Color) {
    val text = Color(0xFFF8FAFF)
    val muted = lerp(text, end, 0.20f)
    val divider = lerp(start, text, 0.30f)
    val negative = Color(0xFFFFBDCB)
}

internal data class ThemePalette(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
    val hero: HeroColors,
)

private fun palette(primary: Long, ink: Long, container: Long, onContainer: Long, start: Long, end: Long) =
    ThemePalette(Color(primary), Color(ink), Color(container), Color(onContainer), HeroColors(Color(start), Color(end)))

internal enum class ThemeColor(val label: String, private val light: ThemePalette, private val dark: ThemePalette) {
    FOREST(
        "Forest",
        palette(0xFF315E48, 0xFFFFFDF6, 0xFFDDEADC, 0xFF20402E, 0xFF294F3B, 0xFF19382F),
        palette(0xFFB5D7BD, 0xFF193324, 0xFF2D4737, 0xFFD8ECDD, 0xFF28463A, 0xFF20392F),
    ),
    OCEAN(
        "Ocean",
        palette(0xFF2754CF, 0xFFFFFFFF, 0xFFE3EBFF, 0xFF16347C, 0xFF23489C, 0xFF15274F),
        palette(0xFFAFC5FF, 0xFF142957, 0xFF263C68, 0xFFDEE8FF, 0xFF203B79, 0xFF152545),
    ),
    PLUM(
        "Plum",
        palette(0xFF684B70, 0xFFFFFDF6, 0xFFEDE2EF, 0xFF472B52, 0xFF594361, 0xFF3D2B49),
        palette(0xFFDEC0E6, 0xFF3B2B42, 0xFF45344A, 0xFFF0DEF4, 0xFF473B50, 0xFF352B40),
    ),
    CLAY(
        "Clay",
        palette(0xFF834E3C, 0xFFFFFDF6, 0xFFF5E2D8, 0xFF5D3328, 0xFF694737, 0xFF513429),
        palette(0xFFF2C1AB, 0xFF482C23, 0xFF4D362D, 0xFFF7DCD0, 0xFF533C32, 0xFF422F28),
    ),
    GOLD(
        "Gold",
        palette(0xFF755823, 0xFFFFFDF6, 0xFFF3E7CD, 0xFF513A17, 0xFF5B4928, 0xFF41351E),
        palette(0xFFEBD39C, 0xFF3D3018, 0xFF4B3F26, 0xFFF4E5C6, 0xFF514329, 0xFF3D3423),
    ),
    ;

    fun palette(isDark: Boolean): ThemePalette = if (isDark) dark else light

    fun scheme(isDark: Boolean): ColorScheme {
        val base = if (isDark) spareDark else spareLight
        val active = palette(isDark)
        return base.copy(
            primary = active.primary,
            onPrimary = active.onPrimary,
            primaryContainer = active.container,
            onPrimaryContainer = active.onContainer,
            inversePrimary = palette(!isDark).primary,
            secondary = active.primary,
            onSecondary = active.onPrimary,
            secondaryContainer = lerp(base.secondaryContainer, active.container, 0.72f),
            onSecondaryContainer = active.onContainer,
            surfaceTint = active.primary,
        )
    }
}

internal val LocalHero = staticCompositionLocalOf { ThemeColor.OCEAN.palette(false).hero }

private fun type(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
)

private val spareTypography = Typography(
    displayLarge = type(43, 51, FontWeight.SemiBold).copy(letterSpacing = (-1.25).sp),
    headlineLarge = type(29, 36, FontWeight.Bold).copy(letterSpacing = (-0.65).sp),
    headlineMedium = type(25, 32, FontWeight.SemiBold).copy(letterSpacing = (-0.4).sp),
    headlineSmall = type(22, 29, FontWeight.SemiBold),
    titleLarge = type(19, 26, FontWeight.SemiBold),
    titleMedium = type(16, 22, FontWeight.Medium),
    titleSmall = type(14, 20, FontWeight.Medium),
    bodyLarge = type(16, 24),
    bodyMedium = type(14, 21),
    bodySmall = type(12, 18),
    labelLarge = type(14, 20, FontWeight.SemiBold),
    labelMedium = type(12, 17, FontWeight.Medium),
    labelSmall = type(11, 15, FontWeight.Medium),
)

@Composable
internal fun SpareTheme(dark: Boolean, color: ThemeColor, content: @Composable () -> Unit) {
    val scheme = remember(dark, color) { color.scheme(dark) }
    CompositionLocalProvider(LocalHero provides color.palette(dark).hero) {
        MaterialTheme(
            colorScheme = scheme,
            typography = spareTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(8.dp),
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(15.dp),
                extraLarge = RoundedCornerShape(20.dp),
            ),
            content = content,
        )
    }
}
