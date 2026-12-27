package com.zlc.apkmanager.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 驾驶舱风格：上半部是近黑的“仪表台”（任何模式都是深色），下半部是一张 28dp 圆角的面板，
 * 面板跟随手机的浅色 / 深色模式。颜色只用来表示状态，紫色只用在选中的标签上。
 */
object Deck {
    val Canvas = Color(0xFF1C1C1E)
    val Panel = Color(0xFF2A2A2E)
    val Hairline = Color(0xFF3F3F45)
    val Ink = Color.White
    val Sub = Color(0xFFB5B4C2)
    val Faint = Color(0xFF8E8DA0)

    val Ok = Color(0xFF1DB954)
    val Caution = Color(0xFFF5A623)
    val Alert = Color(0xFFE5383B)
    val AlertOnDark = Color(0xFFFF7B7D)
    val Violet = Color(0xFF8E7CF8)
}

private val LightSheet = lightColorScheme(
    primary = Color(0xFF111114),
    onPrimary = Color.White,
    background = Deck.Canvas,
    onBackground = Color.White,
    surface = Color.White,
    onSurface = Color(0xFF111114),
    onSurfaceVariant = Color(0xFF6B6B73),
    outline = Color(0xFF85858E),
    outlineVariant = Color(0xFFE6E6EA),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFECECF0),
    surfaceContainerHighest = Color(0xFFECECF0),
    surfaceVariant = Color(0xFFECECF0),
    error = Color(0xFFC9292C),
)

private val DarkSheet = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF111114),
    background = Deck.Canvas,
    onBackground = Color.White,
    surface = Deck.Panel,
    onSurface = Color.White,
    onSurfaceVariant = Deck.Sub,
    outline = Color(0xFF9A99AB),
    outlineVariant = Color(0xFF414147),
    surfaceContainer = Color(0xFF333338),
    surfaceContainerHigh = Color(0xFF3A3A3F),
    surfaceContainerHighest = Color(0xFF3A3A3F),
    surfaceVariant = Color(0xFF3A3A3F),
    error = Deck.AlertOnDark,
)

/** 字号表；数字一律等宽（tnum） */
object Type {
    private const val TNUM = "tnum"
    val Countdown = TextStyle(fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, fontFeatureSettings = TNUM)
    val Figure = TextStyle(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, fontFeatureSettings = TNUM)
    val Title = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em)
    val SheetTitle = TextStyle(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
    val Value = TextStyle(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TNUM)
    val Body = TextStyle(fontSize = 14.5.sp, lineHeight = 23.sp)
    val Meta = TextStyle(fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = TNUM)
    val Eyebrow = TextStyle(fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.02.em, fontFeatureSettings = TNUM)
    val Button = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun ApkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkSheet else LightSheet, content = content)
}
