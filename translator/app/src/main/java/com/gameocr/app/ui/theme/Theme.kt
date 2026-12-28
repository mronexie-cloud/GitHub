package com.gameocr.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// "Apricot Orb": warm cream surfaces, one tangerine accent, warm brown ink. No cool greys or blues.
val Tangerine = Color(0xFFF26B1D)
val WashPeach = Color(0xFFFFD9B8)
val WashPeachDark = Color(0xFF3A2618)
val WashTangerine = Color(0xFFFF9A5A)
val WashTangerineDark = Color(0xFF7A3A14)
val OrbPink = Color(0xFFFF6FB0)
val OrbCoral = Color(0xFFFF5A4E)
val OrbAmber = Color(0xFFFFC21A)

/** Light scheme. Every Material3 surface tone is set, so nothing falls back to the stock purple tint. */
internal val ApricotLight = lightColorScheme(
    primary = Tangerine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3CB),
    onPrimaryContainer = Color(0xFF6B2F0C),

    secondary = Color(0xFFA8501A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3CB),
    onSecondaryContainer = Color(0xFF6B2F0C),

    tertiary = Color(0xFF8A5A2B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF8EBD8),
    onTertiaryContainer = Color(0xFF55350F),

    background = Color(0xFFFBF6EF),
    onBackground = Color(0xFF2F2B28),
    surface = Color.White,
    onSurface = Color(0xFF2F2B28),
    surfaceVariant = Color(0xFFF8F2EA),
    onSurfaceVariant = Color(0xFF7D756D),

    surfaceTint = Tangerine,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFEDE3D7),
    surfaceContainer = Color(0xFFF8F2EA),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFDF9F3),
    surfaceContainerHigh = Color(0xFFF3EADF),
    surfaceContainerHighest = Color(0xFFEDE3D7),

    inverseSurface = Color(0xFF3A322C),
    inverseOnSurface = Color(0xFFFBF6EF),
    inversePrimary = WashTangerine,

    outline = Color(0xFFD5C4B1),
    outlineVariant = Color(0xFFEDE3D7),
    scrim = Color(0x662F2B28),

    error = Color(0xFFC23B22),
    onError = Color.White,
    errorContainer = Color(0xFFFBE2D9),
    onErrorContainer = Color(0xFF7A2010),
)

internal val ApricotDark = darkColorScheme(
    primary = Tangerine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A2D1A),
    onPrimaryContainer = Color(0xFFFFD9B8),

    secondary = Color(0xFFFFB07A),
    onSecondary = Color(0xFF3A1B08),
    secondaryContainer = Color(0xFF4A2D1A),
    onSecondaryContainer = Color(0xFFFFD9B8),

    tertiary = Color(0xFFE3B98C),
    onTertiary = Color(0xFF3A2618),
    tertiaryContainer = Color(0xFF3A2E22),
    onTertiaryContainer = Color(0xFFF3DDC2),

    background = Color(0xFF1D1916),
    onBackground = Color(0xFFF6EEE5),
    surface = Color(0xFF2A2420),
    onSurface = Color(0xFFF6EEE5),
    surfaceVariant = Color(0xFF241F1B),
    onSurfaceVariant = Color(0xFFA99D90),

    surfaceTint = Tangerine,
    surfaceBright = Color(0xFF3A322C),
    surfaceDim = Color(0xFF1D1916),
    surfaceContainer = Color(0xFF332C27),
    surfaceContainerLowest = Color(0xFF1D1916),
    surfaceContainerLow = Color(0xFF241F1B),
    surfaceContainerHigh = Color(0xFF3A322C),
    surfaceContainerHighest = Color(0xFF453B34),

    inverseSurface = Color(0xFFF6EEE5),
    inverseOnSurface = Color(0xFF2F2B28),
    inversePrimary = Color(0xFFA8501A),

    outline = Color(0xFF5E5148),
    outlineVariant = Color(0xFF3A322C),
    scrim = Color(0x99120E0B),

    error = Color(0xFFFF8A70),
    onError = Color(0xFF3F0F06),
    errorContainer = Color(0xFF55221A),
    onErrorContainer = Color(0xFFFFD5C8),
)

/** Chips and tags are full pills; fields and menus 14, cards 18, panels 24, sheets 28. */
internal val ApricotShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(50),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private fun style(size: Double, line: Double, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.sp,
)

internal val ApricotTypography = Typography(
    displaySmall = style(34.0, 42.0, FontWeight.Bold, -0.5),
    headlineLarge = style(32.0, 40.0, FontWeight.Bold, -0.5),
    headlineMedium = style(28.0, 36.0, FontWeight.Bold, -0.4),
    headlineSmall = style(25.0, 33.0, FontWeight.Bold, -0.3),
    titleLarge = style(21.0, 28.0, FontWeight.Bold, -0.2),
    titleMedium = style(17.0, 24.0, FontWeight.SemiBold),
    titleSmall = style(15.0, 21.0, FontWeight.SemiBold),
    bodyLarge = style(16.5, 24.0, FontWeight.Normal),
    bodyMedium = style(14.5, 21.0, FontWeight.Normal),
    bodySmall = style(12.5, 17.5, FontWeight.Normal),
    labelLarge = style(15.0, 20.0, FontWeight.SemiBold),
    labelMedium = style(12.5, 17.0, FontWeight.Medium),
    labelSmall = style(11.5, 16.0, FontWeight.Medium),
)

/** 主题模式：值与 [com.gameocr.app.data.ThemeModePrefs] 中的常量对应。 */
object ThemeMode {
    const val FOLLOW_SYSTEM = 0
    const val LIGHT = 1
    const val DARK = 2
}

@Composable
fun GameOcrTheme(
    themeMode: Int = ThemeMode.FOLLOW_SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) ApricotDark else ApricotLight,
        shapes = ApricotShapes,
        typography = ApricotTypography,
        content = content
    )
}
