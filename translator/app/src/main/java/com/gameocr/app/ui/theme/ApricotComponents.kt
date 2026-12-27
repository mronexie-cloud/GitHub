package com.gameocr.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement

/** Glow strength at the bottom of a screen: full on the main screens, a soft hint on dense ones. */
internal const val HORIZON_FULL = 1f
internal const val HORIZON_SOFT = 0.3f

@Composable
internal fun isApricotDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Cream page with layered, tilted cream-to-tangerine washes rising from the bottom edge. */
@Composable
internal fun Modifier.apricotHorizon(strength: Float = HORIZON_FULL): Modifier {
    val base = MaterialTheme.colorScheme.background
    val dark = isApricotDark()
    val peach = if (dark) WashPeachDark else WashPeach
    val tangerine = if (dark) WashTangerineDark else WashTangerine
    val reach = if (strength >= HORIZON_FULL) 0.32f else 0.16f
    return drawBehind {
        drawRect(base)
        val h = size.height * reach
        fun wash(top: Float, tilt: Float, from: Color, to: Color) {
            val left = size.height - h * top
            val right = left - h * tilt
            val path = Path().apply {
                moveTo(0f, left)
                cubicTo(size.width * 0.35f, left - h * 0.12f, size.width * 0.65f, right + h * 0.16f, size.width, right)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path, Brush.verticalGradient(listOf(from, to), startY = minOf(left, right), endY = size.height))
        }
        val k = if (strength >= HORIZON_FULL) 1f else strength * 1.6f
        wash(0.80f, 0.20f, peach.copy(alpha = 0f), peach.copy(alpha = 0.75f * k))
        wash(0.52f, -0.16f, peach.copy(alpha = 0f), tangerine.copy(alpha = 0.42f * k))
        wash(0.24f, 0.14f, tangerine.copy(alpha = 0f), tangerine.copy(alpha = 0.55f * k))
    }
}

/** The faceless gradient orb, the only place the pink-coral-amber gradient is used. */
@Composable
internal fun ApricotOrb(size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f) {
    Box(
        modifier
            .size(size)
            .drawBehind {
                val r = this.size.minDimension / 2f
                drawCircle(
                    brush = Brush.linearGradient(
                        0f to OrbPink, 0.5f to OrbCoral, 1f to OrbAmber,
                        start = Offset(r * 0.3f, r * 0.3f),
                        end = Offset(r * 1.7f, r * 1.7f),
                    ),
                    radius = r,
                    alpha = alpha,
                )
                val light = Offset(r * 0.68f, r * 0.6f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0f)),
                        center = light,
                        radius = r * 0.62f,
                    ),
                    radius = r * 0.62f,
                    center = light,
                    alpha = alpha,
                )
            }
    )
}

/** Soft warm card shadow. */
@Composable
internal fun Modifier.apricotShadow(shape: Shape, elevation: Dp = 6.dp): Modifier {
    if (isApricotDark()) return this
    val tint = Color(0xFFC9884F)
    return shadow(elevation, shape, clip = false, ambientColor = tint.copy(alpha = 0.35f), spotColor = tint.copy(alpha = 0.35f))
}

/** Glow under the single primary pill of a screen. */
internal fun Modifier.apricotPillShadow(enabled: Boolean = true): Modifier =
    if (enabled) {
        shadow(10.dp, CircleShape, clip = false,
            ambientColor = Tangerine.copy(alpha = 0.5f), spotColor = Tangerine.copy(alpha = 0.6f))
    } else {
        this
    }

@Composable
internal fun apricotGlass(): Color = MaterialTheme.colorScheme.surface.copy(alpha = if (isApricotDark()) 0.8f else 0.72f)

/** Glass pill with an icon and a label, for quiet actions in the top bar. */
@Composable
internal fun GlassPill(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 40.dp),
        shape = CircleShape,
        color = apricotGlass(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.height(40.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/**
 * Drop-in for the Material Scaffold (imported as `Scaffold`): the page sits on the cream backdrop
 * with a soft glow at the bottom.
 */
@Composable
internal fun ApricotScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    horizon: Float = HORIZON_SOFT,
    content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize().apricotHorizon(horizon),
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        content = content,
    )
}

/** Drop-in for the Material TopAppBar (imported as `TopAppBar`): cream bar, back button on a glass disc. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApricotTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
    ),
) {
    TopAppBar(
        title = title,
        modifier = modifier,
        navigationIcon = {
            if (navigationIcon != null) {
                Box(
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                    navigationIcon()
                }
            }
        },
        actions = actions,
        colors = colors,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApricotCenterTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    CenterAlignedTopAppBar(
        title = title,
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/** Drop-in for SecondaryTabRow (imported under that name): no white strip on the cream page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApricotTabRow(
    selectedTabIndex: Int,
    modifier: Modifier = Modifier,
    tabs: @Composable () -> Unit,
) {
    SecondaryTabRow(
        selectedTabIndex = selectedTabIndex,
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        tabs = tabs,
    )
}

/** Empty list: a dimmed orb above the text. */
@Composable
internal fun ApricotEmptyText(text: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ApricotOrb(size = 72.dp, alpha = 0.6f)
        Text(text, color = color, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}
