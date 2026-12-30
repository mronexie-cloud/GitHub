package com.zlc.shenxing

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val GAIT_ICONS = listOf(Icons.AutoMirrored.Rounded.DirectionsWalk, Icons.AutoMirrored.Rounded.DirectionsRun, Icons.AutoMirrored.Rounded.DirectionsBike, Icons.Rounded.DirectionsCar)

@Composable
fun Txt(s: String, style: TextStyle = T.body, color: Color = pal.ink, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    Text(s, modifier, color, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Ico(i: ImageVector, label: String?, tint: Color = pal.ink, size: Dp = 22.dp, modifier: Modifier = Modifier) = Icon(i, label, modifier.size(size), tint)

/** Floating surface over the map. */
@Composable
fun Modifier.floating(r: Dp, elevation: Dp = 10.dp): Modifier {
    val s = RoundedCornerShape(r)
    val p = pal
    return this.shadow(elevation, s, ambientColor = Color.Black.copy(.25f), spotColor = Color.Black.copy(.30f)).background(p.card, s).then(if (p.dark) Modifier.border(.5.dp, p.line, s) else Modifier)
}

@Composable
fun Big(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, bg: Color = pal.main, fg: Color = pal.onMain, enabled: Boolean = true, onClick: () -> Unit) {
    Row(modifier.height(52.dp).press(enabled, onClick = onClick).background(if (enabled) bg else pal.sunk, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp), Arrangement.Center, Alignment.CenterVertically) {
        val c = if (enabled) fg else pal.ink3
        if (icon != null) { Ico(icon, null, c, 21.dp); Spacer(Modifier.width(7.dp)) }
        Txt(text, T.head, c, lines = 1)
    }
}

@Composable
fun Square(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, tint: Color = pal.ink, enabled: Boolean = true, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) pal.sealSoft else pal.sunk, label = "bg")
    Box(modifier.size(52.dp).press(enabled, label, onClick).background(bg, RoundedCornerShape(16.dp)), Alignment.Center) { Ico(icon, label, if (!enabled) pal.ink3.copy(.5f) else if (on) pal.seal else tint) }
}

@Composable
fun Chip(text: String, on: Boolean = false, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) pal.sealSoft else pal.sunk, label = "bg")
    val c = if (on) pal.seal else pal.ink2
    Row(modifier.height(38.dp).press(onClick = onClick).background(bg, CircleShape).padding(horizontal = 13.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Ico(icon, null, c, 17.dp); Spacer(Modifier.width(5.dp)) }
        Txt(text, T.small.copy(fontWeight = T.bold.fontWeight), c, lines = 1)
    }
}

/** Two- or three-way switch with a sliding thumb. */
@Composable
fun Segments(items: List<String>, at: Int, modifier: Modifier = Modifier, height: Dp = 40.dp, onPick: (Int) -> Unit) {
    BoxWithConstraints(modifier.height(height).background(pal.sunk, RoundedCornerShape(13.dp)).padding(3.dp)) {
        val w = maxWidth / items.size
        val x by animateDpAsState(w * at, spring(dampingRatio = .82f, stiffness = 520f), label = "seg")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().shadow(2.dp, RoundedCornerShape(10.dp)).background(if (pal.dark) Color(0xFF3A3F45) else Color.White, RoundedCornerShape(10.dp)))
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, s ->
                Box(Modifier.weight(1f).fillMaxHeight().press { onPick(i) }, Alignment.Center) { Txt(s, T.small.copy(fontWeight = T.bold.fontWeight), if (i == at) pal.ink else pal.ink2, lines = 1) }
            }
        }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, options: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, bg: Color = pal.sunk, lead: ImageVector? = null) {
    Row(modifier.heightIn(min = 50.dp).background(bg, RoundedCornerShape(15.dp)).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { Ico(lead, null, pal.ink3, 20.dp); Spacer(Modifier.width(9.dp)) }
        BasicTextField(value, onChange, Modifier.weight(1f), textStyle = T.body.copy(color = pal.ink), cursorBrush = SolidColor(pal.seal), singleLine = true, keyboardOptions = options, keyboardActions = actions) { inner ->
            Box(contentAlignment = Alignment.CenterStart) { if (value.isEmpty()) Txt(hint, T.body, pal.ink3, lines = 1); inner() }
        }
        if (value.isNotEmpty()) Box(Modifier.size(40.dp).press(label = "清空") { onChange("") }, Alignment.Center) { Ico(Icons.Rounded.Close, "清空", pal.ink3, 18.dp) }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).press(label = "返回", onClick = onBack), Alignment.Center) { Ico(Icons.AutoMirrored.Rounded.ArrowBack, "返回", size = 24.dp) }
        Txt(title, T.title, modifier = Modifier.weight(1f).padding(start = 2.dp), lines = 1)
        trailing()
    }
}

@Composable
fun Group(title: String? = null, foot: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Txt(title, T.small, pal.ink2, Modifier.padding(start = 30.dp, top = 20.dp, bottom = 7.dp))
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(pal.card), content = content)
    if (foot != null) Txt(foot, T.small, pal.ink3, Modifier.padding(start = 30.dp, end = 30.dp, top = 7.dp))
}

@Composable
fun Hair() = Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(.7.dp).background(pal.line))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = pal.card, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(38.dp, 4.5.dp).background(pal.line, CircleShape)) }) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), content = content)
    }
}

@Composable
fun Tick(on: Boolean, label: String, onChange: (Boolean) -> Unit) = Switch(on, onChange, colors = SwitchDefaults.colors(
    checkedTrackColor = pal.live, checkedThumbColor = Color.White, uncheckedTrackColor = pal.sunk, uncheckedThumbColor = pal.ink3, uncheckedBorderColor = pal.line),
    interactionSource = remember { MutableInteractionSource() })
