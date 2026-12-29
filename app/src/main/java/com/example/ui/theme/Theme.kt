package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class EInkThemeMode(val label: String) {
    PURE_EINK("Pure E-Ink"),
    WARM_PAPER("Warm Paper"),
    NIGHT_INK("Night Ink")
}

@Immutable
data class InkwellExtendedColors(
    val borderStrong: Color,
    val borderSubtle: Color,
    val highlightFill: Color,
    val accentRibbon: Color,
    val isDark: Boolean,
    val isPureEInk: Boolean
)

val LocalInkwellColors = staticCompositionLocalOf {
    InkwellExtendedColors(
        borderStrong = EInkHairline,
        borderSubtle = EInkHairlineSubtle,
        highlightFill = EInkHighlightYellow,
        accentRibbon = EInkOxblood,
        isDark = false,
        isPureEInk = true
    )
}

private val PureEInkColorScheme = lightColorScheme(
    primary = EInkInkBlack,
    onPrimary = EInkPaperWhite,
    primaryContainer = EInkSurfaceTint,
    onPrimaryContainer = EInkInkBlack,
    secondary = EInkOxblood,
    onSecondary = EInkPaperWhite,
    secondaryContainer = EInkOxbloodContainer,
    onSecondaryContainer = EInkOxblood,
    tertiary = EInkInkSecondary,
    onTertiary = EInkPaperWhite,
    background = EInkPaperWhite,
    onBackground = EInkInkBlack,
    surface = EInkPaperWhite,
    onSurface = EInkInkBlack,
    surfaceVariant = EInkSurfaceTint,
    onSurfaceVariant = EInkInkSecondary,
    outline = EInkHairline,
    outlineVariant = EInkHairlineSubtle,
    error = EInkOxblood,
    onError = EInkPaperWhite
)

private val WarmPaperColorScheme = lightColorScheme(
    primary = WarmPaperInk,
    onPrimary = WarmPaperBg,
    primaryContainer = WarmPaperSurface,
    onPrimaryContainer = WarmPaperInk,
    secondary = WarmPaperAccent,
    onSecondary = WarmPaperBg,
    secondaryContainer = WarmPaperAccentContainer,
    onSecondaryContainer = WarmPaperAccent,
    tertiary = WarmPaperInkSecondary,
    onTertiary = WarmPaperBg,
    background = WarmPaperBg,
    onBackground = WarmPaperInk,
    surface = WarmPaperBg,
    onSurface = WarmPaperInk,
    surfaceVariant = WarmPaperSurface,
    onSurfaceVariant = WarmPaperInkSecondary,
    outline = WarmPaperHairline,
    outlineVariant = WarmPaperHairlineSubtle,
    error = WarmPaperAccent,
    onError = WarmPaperBg
)

private val NightInkColorScheme = darkColorScheme(
    primary = NightInkText,
    onPrimary = NightInkBg,
    primaryContainer = NightInkSurface,
    onPrimaryContainer = NightInkText,
    secondary = NightInkAccent,
    onSecondary = NightInkBg,
    secondaryContainer = NightInkAccentContainer,
    onSecondaryContainer = NightInkAccent,
    tertiary = NightInkSecondary,
    onTertiary = NightInkBg,
    background = NightInkBg,
    onBackground = NightInkText,
    surface = NightInkBg,
    onSurface = NightInkText,
    surfaceVariant = NightInkSurface,
    onSurfaceVariant = NightInkSecondary,
    outline = NightInkHairline,
    outlineVariant = NightInkHairlineSubtle,
    error = NightInkAccent,
    onError = NightInkBg
)

private val InkwellShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

@Composable
fun InkwellTheme(
    themeMode: EInkThemeMode = EInkThemeMode.PURE_EINK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        EInkThemeMode.PURE_EINK -> PureEInkColorScheme
        EInkThemeMode.WARM_PAPER -> WarmPaperColorScheme
        EInkThemeMode.NIGHT_INK -> NightInkColorScheme
    }

    val extendedColors = when (themeMode) {
        EInkThemeMode.PURE_EINK -> InkwellExtendedColors(
            borderStrong = EInkHairline,
            borderSubtle = EInkHairlineSubtle,
            highlightFill = EInkHighlightYellow,
            accentRibbon = EInkOxblood,
            isDark = false,
            isPureEInk = true
        )
        EInkThemeMode.WARM_PAPER -> InkwellExtendedColors(
            borderStrong = WarmPaperHairline,
            borderSubtle = WarmPaperHairlineSubtle,
            highlightFill = WarmHighlight,
            accentRibbon = WarmPaperAccent,
            isDark = false,
            isPureEInk = false
        )
        EInkThemeMode.NIGHT_INK -> InkwellExtendedColors(
            borderStrong = NightInkHairline,
            borderSubtle = NightInkHairlineSubtle,
            highlightFill = NightHighlight,
            accentRibbon = NightInkAccent,
            isDark = true,
            isPureEInk = false
        )
    }

    CompositionLocalProvider(LocalInkwellColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = InkwellShapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    InkwellTheme(themeMode = EInkThemeMode.PURE_EINK, content = content)
}
