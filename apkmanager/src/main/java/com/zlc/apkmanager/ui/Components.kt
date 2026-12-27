package com.zlc.apkmanager.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.util.LruCache
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** 应用图标缓存，最多占用约 24MB 内存 */
object IconCache {
    private const val SIZE_PX = 168
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun peek(pkg: String): ImageBitmap? = cache.get(pkg)

    suspend fun load(context: Context, pkg: String): ImageBitmap? =
        cache.get(pkg) ?: withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(pkg)
                    .toBitmap(SIZE_PX, SIZE_PX)
                    .asImageBitmap()
            }.getOrNull()?.also { cache.put(pkg, it) }
        }
}

@Composable
fun AppIcon(packageName: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState(initialValue = IconCache.peek(packageName), packageName) {
        if (value == null) value = IconCache.load(context, packageName)
    }
    val b = bitmap
    if (b != null) {
        Image(bitmap = b, contentDescription = null, modifier = modifier.size(size))
    } else {
        Box(
            modifier
                .size(size)
                .clip(RoundedCornerShape(size / 4))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

/** 按下时缩到 0.97 的可点区域 */
@Composable
fun Modifier.press(enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "press")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(source, indication = null, enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
}

/** 圆形图标按钮（仪表台上用） */
@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Deck.Panel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = Deck.Ink, modifier = Modifier.size(20.dp))
        }
    }
}

/** 仪表台顶部：返回键 + 小字 + 标题 + 右侧按钮 */
@Composable
fun StageHeader(
    title: String,
    eyebrow: String? = null,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = if (onBack != null) 12.dp else 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            if (eyebrow != null) Text(eyebrow, style = Type.Eyebrow, color = Deck.Sub)
            Text(title, style = if (onBack != null) Type.SheetTitle else Type.Title, color = Deck.Ink)
        }
        action()
    }
}

/** 状态胶囊：颜色只表示状态 */
@Composable
fun StatePill(text: String, color: Color, dark: Boolean = false) {
    Row(
        Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(color)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (dark) Color(0xFF111114) else Color.White
        Box(Modifier.size(6.dp).clip(CircleShape).background(ink))
        Spacer(Modifier.width(6.dp))
        Text(text, style = Type.Meta.copy(fontWeight = FontWeight.SemiBold), color = ink)
    }
}

/**
 * 圆形刻度盘。progress 是白色圆弧的长度；live 为真时圆弧末端有一个发光的绿点。
 * 没有数据时只剩细线和点线，像关着的仪表。
 */
@Composable
fun Dial(
    progress: Float,
    live: Boolean,
    modifier: Modifier = Modifier,
    ticks: Int = 60,
    content: @Composable () -> Unit,
) {
    val sweep by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "dial")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val tick = r * 0.075f
            for (i in 0 until ticks) {
                val a = Math.toRadians(i * 360.0 / ticks - 90)
                val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                val major = i % (ticks / 12) == 0
                drawLine(
                    if (major) Deck.Sub else Deck.Hairline,
                    c + dir * (r - tick * (if (major) 1.35f else 1f)), c + dir * r,
                    strokeWidth = (if (major) 1.4f else 1f).dp.toPx(),
                )
            }
            val ring = r * 0.8f
            drawCircle(Deck.Hairline, ring * 0.8f, c, style = Stroke(1.dp.toPx()))
            drawCircle(
                Deck.Faint, ring, c,
                style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.dp.toPx()))),
            )
            if (sweep > 0.002f) {
                drawArc(
                    Deck.Ink, -90f, 360f * sweep, false,
                    topLeft = c - Offset(ring, ring), size = Size(ring * 2, ring * 2),
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            if (live) {
                val a = Math.toRadians(360.0 * sweep - 90)
                val at = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * ring
                drawCircle(Brush.radialGradient(listOf(Deck.Ok.copy(alpha = .55f), Color.Transparent), at, 16.dp.toPx()), 16.dp.toPx(), at)
                drawCircle(Deck.Ok, 6.dp.toPx(), at)
            }
        }
        content()
    }
}

/** 标签和数值之间的点线 */
@Composable
fun Leader(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.height(8.dp)) {
        drawLine(
            color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.6.dp.toPx(),
            cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 4.5.dp.toPx())),
        )
    }
}

/** 左边内容 ···· 右边内容：右边永远贴右对齐，点线填满中间 */
@Composable
fun LeaderRow(modifier: Modifier = Modifier, start: @Composable () -> Unit, end: @Composable () -> Unit) {
    Layout(
        content = {
            Box { start() }
            Leader()
            Box { end() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { items, limits ->
        val w = limits.maxWidth
        val gap = 8.dp.roundToPx()
        val right = items[2].measure(Constraints(maxWidth = w * 7 / 10))
        val left = items[0].measure(Constraints(maxWidth = (w - right.width - gap * 2).coerceAtLeast(0)))
        val lead = (w - left.width - right.width - gap * 2).coerceAtLeast(0)
        val dots = items[1].measure(Constraints(minWidth = lead, maxWidth = lead))
        val h = maxOf(left.height, right.height)
        layout(w, h) {
            left.placeRelative(0, (h - left.height) / 2)
            if (lead > gap) dots.placeRelative(left.width + gap, (h - dots.height) / 2)
            right.placeRelative(w - right.width, (h - right.height) / 2)
        }
    }
}

/** 整页滚动时，状态栏后面垫一条深色，免得内容和时间、电量叠在一起 */
@Composable
fun StatusBarScrim() {
    Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Deck.Canvas))
}

/** 压在仪表台上的面板 */
@Composable
fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

/** 面板里的一节：标题 + 内容 */
@Composable
fun Section(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 26.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Type.SheetTitle, modifier = Modifier.weight(1f))
            if (trailing != null) Text(trailing, style = Type.Value, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** 大按钮（胶囊） */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier
            .fillMaxWidth()
            .press(onClick = onClick)
            .height(52.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.Button, color = content) }
}

fun formatDate(time: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(time))

fun formatSize(context: Context, bytes: Long): String =
    Formatter.formatShortFileSize(context, bytes)

fun sdkLabel(api: Int): String {
    val version = when (api) {
        21 -> "5.0"; 22 -> "5.1"; 23 -> "6"; 24 -> "7.0"; 25 -> "7.1"
        26 -> "8.0"; 27 -> "8.1"; 28 -> "9"; 29 -> "10"; 30 -> "11"
        31 -> "12"; 32 -> "12L"; 33 -> "13"; 34 -> "14"; 35 -> "15"; 36 -> "16"
        else -> null
    }
    return if (version != null) "API $api · Android $version" else "API $api"
}

/** 安全地打开页面，打不开时提示，不会闪退 */
fun Context.safeStart(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "无法打开", Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(this, "没有权限打开", Toast.LENGTH_SHORT).show()
    }
}
