package com.zlc.bilingual.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 杏色主题：奶油底色、白卡片、底部一片暖橙色的“地平线”，只有一个主色（橙） */
@Immutable
data class Palette(
    val bg: Color,
    val card: Color,
    val warm: Color,
    val hairline: Color,
    val border: Color,
    val ink: Color,
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val peach: Color,
    val wash: Color,
    val floor: Color,
    val tint: Color,
    val tintInk: Color,
    val you: Color,
    val other: Color,
    val error: Color,
    val glass: Color,
    val shadow: Color,
) {
    val primary = Color(0xFFF26B1D)
}

private val LightPalette = Palette(
    bg = Color(0xFFFBF6EF), card = Color.White, warm = Color(0xFFF8F2EA),
    hairline = Color(0xFFEDE3D7), border = Color(0xFFE6D8C8),
    ink = Color(0xFF2F2B28), text = Color(0xFF3E3935), secondary = Color(0xFF7D756D), tertiary = Color(0xFFADA49A),
    peach = Color(0xFFFFD9B8), wash = Color(0xFFFF9A5A), floor = Color(0xFFFFC79C),
    tint = Color(0xFFFFEBDA), tintInk = Color(0xFFC24E0C),
    you = Color(0xFF3D5BFF), other = Color(0xFFFF6A4D), error = Color(0xFFD2452A),
    glass = Color(0xD9FFFFFF), shadow = Color(0xFFC9884F),
)

private val DarkPalette = Palette(
    bg = Color(0xFF1D1916), card = Color(0xFF2A2420), warm = Color(0xFF241F1B),
    hairline = Color(0xFF3A322C), border = Color(0xFF3A322C),
    ink = Color(0xFFF6EEE5), text = Color(0xFFE2D8CD), secondary = Color(0xFFA99D90), tertiary = Color(0xFF766B60),
    peach = Color(0xFF3A2618), wash = Color(0xFF7A3A14), floor = Color(0xFF55290F),
    tint = Color(0xFF43291A), tintInk = Color(0xFFFFB07C),
    you = Color(0xFF7C90FF), other = Color(0xFFFF8064), error = Color(0xFFFF8A6B),
    glass = Color(0xD93A322C), shadow = Color(0xFF000000),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

private val Type = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.5.sp),
    bodySmall = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun BilingualTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.primary, onPrimary = Color.White,
        primaryContainer = p.tint, onPrimaryContainer = p.ink,
        secondary = p.tintInk, onSecondary = p.card,
        secondaryContainer = p.tint, onSecondaryContainer = p.ink,
        tertiary = p.other, onTertiary = Color.White, tertiaryContainer = p.tint, onTertiaryContainer = p.ink,
        background = p.bg, onBackground = p.ink,
        surface = p.bg, onSurface = p.ink,
        surfaceVariant = p.warm, onSurfaceVariant = p.secondary,
        surfaceTint = p.card,
        surfaceBright = p.card, surfaceDim = p.warm,
        surfaceContainerLowest = p.card, surfaceContainerLow = p.card, surfaceContainer = p.card,
        surfaceContainerHigh = p.card, surfaceContainerHighest = p.warm,
        outline = p.border, outlineVariant = p.hairline,
        error = p.error,
        inverseSurface = Color(0xFF3A2E26), inverseOnSurface = Color(0xFFFBF6EF),
        scrim = Color(0xFF2F1E12),
    )
    CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.ink) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}
