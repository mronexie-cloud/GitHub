package com.zlc.shenxing

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Ink on rice paper, one vermilion seal. */
@Immutable
data class Pal(
    val dark: Boolean, val page: Color, val card: Color, val sunk: Color, val line: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val main: Color, val onMain: Color,
    val seal: Color, val sealSoft: Color, val live: Color, val liveSoft: Color,
)

private val Day = Pal(false, Color(0xFFF4F2ED), Color(0xFFFFFFFF), Color(0x0F1F1A10), Color(0x14161A1F),
    Color(0xFF1A1D22), Color(0xFF5E646D), Color(0xFF8A9099), Color(0xFF1A1D22), Color.White,
    Color(0xFFD93A25), Color(0xFFFBE9E5), Color(0xFF0B7F56), Color(0xFFE1F3EB))
private val Night = Pal(true, Color(0xFF121417), Color(0xFF1D2024), Color(0x14FFFFFF), Color(0x1FFFFFFF),
    Color(0xFFF1F2F3), Color(0xFFB0B6BE), Color(0xFF8D949D), Color(0xFFF1F2F3), Color(0xFF16181B),
    Color(0xFFFF6B54), Color(0xFF3A2420), Color(0xFF43C893), Color(0xFF17332A))

val LocalPal = staticCompositionLocalOf { Day }
val pal: Pal @Composable get() = LocalPal.current

object T {
    val title = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
    val head = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 21.sp)
    val bold = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val num = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum")
}

@Composable
fun ShenxingTheme(content: @Composable () -> Unit) {
    val p = if (isSystemInDarkTheme()) Night else Day
    val m = if (p.dark) darkColorScheme(primary = p.seal, surface = p.card, onSurface = p.ink, background = p.page, surfaceContainerHigh = p.card, onSurfaceVariant = p.ink2, outline = p.ink3, primaryContainer = p.sealSoft)
    else lightColorScheme(primary = p.seal, surface = p.card, onSurface = p.ink, background = p.page, surfaceContainerHigh = p.card, onSurfaceVariant = p.ink2, outline = p.ink3, primaryContainer = p.sealSoft)
    MaterialTheme(colorScheme = m) { CompositionLocalProvider(LocalPal provides p, LocalContentColor provides p.ink, content = content) }
}

/** Tap target that dips slightly under the finger instead of rippling. */
fun Modifier.press(enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .955f else 1f, spring(dampingRatio = .6f, stiffness = 700f), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }.clickable(src, null, enabled, label, Role.Button, onClick)
}
