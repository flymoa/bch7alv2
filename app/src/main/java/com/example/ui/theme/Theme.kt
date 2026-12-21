package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val labelFr: String) {
    SYSTEM("Système"),
    LIGHT("Clair"),
    DARK("Sombre"),
}

@Immutable
data class Bch7alSemanticColors(
    val background: Color,
    val surface: Color,
    val elevatedSurface: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val disabled: Color,
    val chartColors: List<Color>,
    val isDark: Boolean,
)

private val LightSemantic = Bch7alSemanticColors(
    background = LightBackground,
    surface = LightSurface,
    elevatedSurface = LightElevatedSurface,
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    border = LightBorder,
    success = LightSuccess,
    successContainer = LightSuccessContainer,
    warning = LightWarning,
    warningContainer = LightWarningContainer,
    error = LightError,
    errorContainer = LightErrorContainer,
    info = LightInfo,
    infoContainer = LightInfoContainer,
    disabled = LightDisabled,
    chartColors = LightChartColors,
    isDark = false,
)

private val DarkSemantic = Bch7alSemanticColors(
    background = DarkBackground,
    surface = DarkSurface,
    elevatedSurface = DarkElevatedSurface,
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    border = DarkBorder,
    success = DarkSuccess,
    successContainer = DarkSuccessContainer,
    warning = DarkWarning,
    warningContainer = DarkWarningContainer,
    error = DarkError,
    errorContainer = DarkErrorContainer,
    info = DarkInfo,
    infoContainer = DarkInfoContainer,
    disabled = DarkDisabled,
    chartColors = DarkChartColors,
    isDark = true,
)

private val LocalBch7alColors = staticCompositionLocalOf { LightSemantic }

// Strict 4/8-pt spacing system
object Spacing {
    val fine = 4.dp
    val tight = 8.dp
    val standard = 16.dp
    val group = 24.dp
    val section = 32.dp
    val large = 48.dp
    val minTouch = 48.dp
}

// Nested corner radii: inner = outer - padding
object Radii {
    val sheet = 20.dp
    val panel = 16.dp
    val control = 12.dp
    val inner = 8.dp
    val dot = 6.dp
}

private val Bch7alShapes = Shapes(
    small = RoundedCornerShape(Radii.inner),
    medium = RoundedCornerShape(Radii.control),
    large = RoundedCornerShape(Radii.panel),
    extraLarge = RoundedCornerShape(Radii.sheet),
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightInfo,
    onSecondary = Color.White,
    secondaryContainer = LightInfoContainer,
    onSecondaryContainer = LightInfo,
    tertiary = LightWarning,
    onTertiary = Color.White,
    tertiaryContainer = LightWarningContainer,
    onTertiaryContainer = LightWarning,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevatedSurface,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightElevatedSurface,
    surfaceContainerHigh = LightElevatedSurface,
    surfaceContainerHighest = LightElevatedSurface,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightError,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkInfo,
    onSecondary = Color(0xFF0A1F30),
    secondaryContainer = DarkInfoContainer,
    onSecondaryContainer = DarkInfo,
    tertiary = DarkWarning,
    onTertiary = Color(0xFF2E1E06),
    tertiaryContainer = DarkWarningContainer,
    onTertiaryContainer = DarkWarning,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevatedSurface,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkElevatedSurface,
    surfaceContainerHighest = DarkElevatedSurface,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkError,
    onError = Color(0xFF33110D),
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkError,
)

object Bch7alTheme {
    val colors: Bch7alSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBch7alColors.current
}

@Composable
fun Bch7alTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semantic = if (useDark) DarkSemantic else LightSemantic
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalBch7alColors provides semantic) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Bch7alTypography,
            shapes = Bch7alShapes,
            content = content,
        )
    }
}
