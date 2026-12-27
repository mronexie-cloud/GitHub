package com.zlc.bilingual.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

val Pill = RoundedCornerShape(percent = 50)

/** 内容最底下留给悬浮底部栏的空间 */
val TabBarSpace = 128.dp
private val Ease = CubicBezierEasing(.2f, .8f, .2f, 1f)

/** 白卡片：细边框 + 暖色柔和阴影 */
@Composable
fun Modifier.softCard(shape: Shape = RoundedCornerShape(18.dp), color: Color = LocalPalette.current.card, elevation: Dp = 6.dp): Modifier {
    val p = LocalPalette.current
    return this
        .shadow(elevation, shape, ambientColor = p.shadow.copy(alpha = .35f), spotColor = p.shadow.copy(alpha = .35f))
        .background(color, shape)
        .border(1.dp, p.hairline, shape)
        .clip(shape)
}

/** 按下时轻轻缩小 */
@Composable
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .96f else 1f, tween(140), label = "press")
    return this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = if (down) .82f else 1f }
        .clickable(src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

/** 粉 → 珊瑚 → 琥珀色的小球，App 的唯一形象 */
@Composable
fun Orb(size: Dp, modifier: Modifier = Modifier, breathing: Boolean = false, dim: Boolean = false) {
    val scale = if (breathing) {
        val t = rememberInfiniteTransition(label = "orb")
        t.animateFloat(.96f, 1.06f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "breathe")
    } else null
    Canvas(
        modifier
            .size(size)
            .graphicsLayer {
                val s = scale?.value ?: 1f
                scaleX = s; scaleY = s
                alpha = if (dim) .6f else 1f
            }
    ) {
        val w = this.size.width
        drawCircle(
            Brush.linearGradient(
                0f to Color(0xFFFF6FB0), .5f to Color(0xFFFF5A4E), 1f to Color(0xFFFFC21A),
                start = Offset(w * .12f, w * .12f), end = Offset(w * .88f, w * .88f),
            )
        )
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = .6f), .5f to Color.White.copy(alpha = .15f), 1f to Color.Transparent,
                center = Offset(w * .32f, w * .29f), radius = w * .4f,
            )
        )
    }
}

/** 屏幕底部的暖色“地平线”：两层斜斜的柔和色带。tall = 主页面，否则只是一小片光 */
@Composable
fun Horizon(tall: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val h by animateFloatAsState(if (tall) .30f else .18f, tween(500, easing = Ease), label = "horizon")
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val top = size.height * (1 - h)
        val band = size.height - top
        fun ridge(left: Float, mid: Float, right: Float) = Path().apply {
            moveTo(0f, top + band * left)
            quadraticTo(w * .5f, top + band * mid, w, top + band * right)
            lineTo(w, size.height); lineTo(0f, size.height); close()
        }
        drawPath(ridge(.24f, -.14f, .02f), Brush.verticalGradient(
            0f to p.peach.copy(alpha = .05f), .4f to p.peach.copy(alpha = .75f), 1f to p.peach, startY = top, endY = size.height))
        drawPath(ridge(.28f, .16f, .46f), Brush.verticalGradient(
            0f to p.peach.copy(alpha = 0f), .55f to p.wash.copy(alpha = .22f), 1f to p.wash.copy(alpha = .6f), startY = top + band * .1f, endY = size.height))
    }
}

/** 主按钮：一屏只有一个 */
@Composable
fun PrimaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val p = LocalPalette.current
    PillBase(onClick, modifier
        .shadow(if (enabled) 10.dp else 0.dp, Pill, ambientColor = p.primary, spotColor = p.primary)
        .background(if (enabled) p.primary else p.border, Pill), 54.dp, 24.dp, enabled) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) Color.White else p.secondary) {
            if (icon != null) { Icon(icon, null, Modifier.size(21.dp)); Spacer(Modifier.width(9.dp)) }
            Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

/** 次要按钮：白底细边 */
@Composable
fun SoftPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 40.dp,
) {
    val p = LocalPalette.current
    PillBase(onClick, modifier.background(p.glass, Pill).border(1.dp, p.border, Pill), height, 16.dp, enabled) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) p.text else p.tertiary) {
            if (icon != null) { Icon(icon, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (trailing != null) { Spacer(Modifier.width(3.dp)); Icon(trailing, null, Modifier.size(20.dp), tint = p.tertiary) }
        }
    }
}

@Composable
private fun PillBase(onClick: () -> Unit, modifier: Modifier, height: Dp, pad: Dp, enabled: Boolean, content: @Composable RowScope.() -> Unit) {
    Row(
        // 先接收按压缩放，再画背景，整个按钮一起动
        Modifier.pressable(enabled, onClick).then(modifier).heightIn(min = height).padding(horizontal = pad),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 圆形玻璃图标按钮 */
@Composable
fun GlassButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    tint: Color = LocalPalette.current.ink,
    container: Color = LocalPalette.current.glass,
) {
    val p = LocalPalette.current
    Box(
        modifier
            .pressable(enabled, onClick)
            .size(size)
            .background(container, CircleShape)
            .border(1.dp, p.hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) tint else p.tertiary.copy(alpha = .7f), modifier = Modifier.size(20.dp))
    }
}

/** 小圆点 + 名字：原文是蓝点，译文是珊瑚色点 */
@Composable
fun DotName(name: String, original: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(if (original) p.you else p.other, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = p.ink)
    }
}

/** 页面切换时轻轻浮上来 */
@Composable
fun FadeUp(key: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { a.animateTo(1f, tween(280, easing = Ease)) }
    Box(modifier.graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 10.dp.toPx() }) { content() }
}

/** 从底部滑出的选择列表 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceSheet(
    title: String,
    current: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState((options.indexOfFirst { it.first == current } - 3).coerceAtLeast(0))
    fun close(then: () -> Unit = {}) {
        scope.launch { state.hide() }.invokeOnCompletion { then(); onDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = p.bg,
        scrimColor = Color(0x6B2F1E12),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp).size(width = 40.dp, height = 5.dp).background(p.border, Pill))
        },
    ) {
        Row(Modifier.padding(start = 24.dp, end = 20.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = p.ink, modifier = Modifier.weight(1f))
            GlassButton(Icons.Filled.Close, "关闭", { close() })
        }
        LazyColumn(
            state = list,
            modifier = Modifier.padding(horizontal = 20.dp).heightIn(max = 480.dp).softCard(elevation = 0.dp),
        ) {
            itemsIndexed(options) { i, (value, label) ->
                val on = value == current
                Column(
                    Modifier
                        .fillMaxWidth()
                        .semantics { selected = on; role = Role.RadioButton }
                        .clickable { close { onSelect(value) } }
                ) {
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.hairline)
                    Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = p.ink,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Filled.Check, null, tint = p.primary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        Spacer(Modifier.size(24.dp))
    }
}
