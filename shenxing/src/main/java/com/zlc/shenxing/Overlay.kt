package com.zlc.shenxing

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private class WindowOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val reg = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = reg
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    fun up() { saved.performRestore(null); reg.currentState = Lifecycle.State.RESUMED }
    fun down() { reg.currentState = Lifecycle.State.DESTROYED }
}

/** The joystick and the floating map, drawn over other apps. */
class Overlay(private val svc: Service) {
    private val wm = svc.getSystemService(WindowManager::class.java)

    private inner class Win(val lp: WindowManager.LayoutParams, body: @Composable (Win) -> Unit) {
        val owner = WindowOwner()
        val view = ComposeView(svc).apply {
            setViewTreeLifecycleOwner(owner); setViewTreeSavedStateRegistryOwner(owner)
            setContent { ShenxingTheme { body(this@Win) } }
        }
        fun open(): Boolean { owner.up(); return runCatching { wm.addView(view, lp) }.isSuccess }
        fun close() { owner.down(); runCatching { wm.removeViewImmediate(view) } }
        fun moveTo(x: Int, y: Int) {
            val b = svc.resources.displayMetrics
            lp.x = x.coerceIn(0, (b.widthPixels - view.width).coerceAtLeast(0)); lp.y = y.coerceIn(0, (b.heightPixels - view.height).coerceAtLeast(0))
            runCatching { wm.updateViewLayout(view, lp) }
        }
    }

    private fun params(w: Int, h: Int, focus: Boolean) = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        (if (focus) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        .apply { gravity = Gravity.TOP or Gravity.START; title = "虚拟定位摇杆" }

    private var joy: Win? = null
    private var map: Win? = null

    fun show(on: Boolean) {
        if (!on) { map?.close(); map = null; joy?.close(); joy = null; return }
        if (joy != null || !Engine.canOverlay(svc)) return
        val d = svc.resources.displayMetrics
        val lp = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, false).apply {
            x = if (Store.joyX >= 0) Store.joyX.coerceAtMost(d.widthPixels - (60 * d.density).toInt()) else (14 * d.density).toInt()
            y = if (Store.joyY >= 0) Store.joyY.coerceAtMost(d.heightPixels - (120 * d.density).toInt()) else (78 * d.density).toInt()
        }
        val w = Win(lp) { me ->
            val hide by Engine.cover.collectAsStateWithLifecycle()
            LaunchedEffect(hide) { me.view.visibility = if (hide) android.view.View.GONE else android.view.View.VISIBLE }
            Panel(me)
        }
        if (w.open()) joy = w else Engine.showJoy(false)
    }

    private fun toggleMap() {
        map?.let { it.close(); map = null; return }
        val d = svc.resources.displayMetrics
        val lp = params((minOf(330f, d.widthPixels / d.density - 28) * d.density).toInt(), (430 * d.density).toInt(), true).apply {
            gravity = Gravity.CENTER; softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        val w = Win(lp) { FloatMap { map?.close(); map = null } }
        if (w.open()) map = w
    }

    /** Raw screen coordinates, so the window can follow the finger without feeding back into the gesture. */
    @OptIn(ExperimentalComposeUiApi::class)
    @SuppressLint("ClickableViewAccessibility")
    @Composable
    private fun Modifier.dragWindow(w: Win, onTap: (() -> Unit)? = null): Modifier {
        val s = remember { FloatArray(4) }
        var dragged by remember { mutableStateOf(false) }
        val slop = 8 * svc.resources.displayMetrics.density
        return pointerInteropFilter { e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { s[0] = e.rawX; s[1] = e.rawY; s[2] = w.lp.x.toFloat(); s[3] = w.lp.y.toFloat(); dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragged && hypot(e.rawX - s[0], e.rawY - s[1]) > slop) dragged = true
                    if (dragged) w.moveTo((s[2] + e.rawX - s[0]).roundToInt(), (s[3] + e.rawY - s[1]).roundToInt())
                }
                MotionEvent.ACTION_UP -> if (dragged) { Store.joyX = w.lp.x; Store.joyY = w.lp.y } else onTap?.invoke()
            }
            true
        }
    }

    @Composable
    private fun Panel(w: Win) {
        val live by Engine.live.collectAsStateWithLifecycle()
        val p by Store.prefs.collectAsStateWithLifecycle()
        var open by remember { mutableStateOf(true) }
        // the panel is larger than the ball: keep it on screen after growing
        LaunchedEffect(open) { withFrameNanos {}; withFrameNanos {}; w.moveTo(w.lp.x, w.lp.y) }
        if (!open) {
            Box(Modifier.padding(6.dp).size(50.dp).alpha(p.joyAlpha.toFloat()).floating(25.dp, 5.dp).dragWindow(w) { open = true }.semantics { contentDescription = "展开摇杆" }, Alignment.Center) {
                Ico(Icons.Rounded.SportsEsports, null, if (live.locked) pal.seal else pal.ink, 25.dp)
            }
            return
        }
        val size = listOf(118.dp, 142.dp, 168.dp)[p.joySize]
        Column(Modifier.padding(6.dp).alpha(p.joyAlpha.toFloat()).floating(26.dp, 6.dp).padding(8.dp).width(size + 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).fillMaxHeight().dragWindow(w).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ico(Icons.Rounded.DragIndicator, "拖动摇杆", pal.ink3, 17.dp)
                    Spacer(Modifier.width(4.dp))
                    Txt("${Fmt.kmh(live.speed)} km/h", T.num, if (live.speed > 0) pal.live else pal.ink2, lines = 1)
                }
                Mini(Icons.Rounded.Remove, "收成小球") { open = false }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stick(size, live.locked, p.haptic)
                Column(Modifier.width(48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                    Mini(if (live.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (live.locked) "松开方向" else "锁定方向，自动前进", live.locked) { Engine.lock(!live.locked) }
                    val r = live.route
                    if (r != null && !r.finished) Mini(if (r.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (r.paused) "继续路线" else "暂停路线") { Engine.pause(!r.paused) }
                    Mini(Icons.Rounded.Map, "悬浮地图，传送") { toggleMap() }
                    Mini(Icons.Rounded.OpenInFull, "打开虚拟定位") { svc.startActivity(Intent(svc, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            Row(Modifier.padding(top = 6.dp).fillMaxWidth().height(38.dp).background(pal.sunk, RoundedCornerShape(14.dp)), verticalAlignment = Alignment.CenterVertically) {
                GAIT_ICONS.forEachIndexed { i, ic ->
                    val on = p.gait == i
                    Box(Modifier.weight(1f).fillMaxHeight().press(label = Prefs.GAITS[i]) { Store.set { it.copy(gait = i) } }.padding(3.dp).background(if (on) pal.main else Color.Transparent, RoundedCornerShape(11.dp)), Alignment.Center) {
                        Ico(ic, Prefs.GAITS[i], if (on) pal.onMain else pal.ink2, 20.dp)
                    }
                }
            }
        }
    }

    @Composable
    private fun Mini(i: ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) =
        Box(Modifier.size(38.dp).press(label = label, onClick = onClick).background(if (on) pal.sealSoft else Color.Transparent, RoundedCornerShape(12.dp)), Alignment.Center) { Ico(i, label, if (on) pal.seal else pal.ink2, 20.dp) }

    @Composable
    private fun Stick(size: androidx.compose.ui.unit.Dp, locked: Boolean, haptic: Boolean) {
        var knob by remember { mutableStateOf(Offset.Zero) } // -1..1
        var held by remember { mutableStateOf(false) }
        val view = LocalView.current
        val lockedNow by rememberUpdatedState(locked)
        val hapticNow by rememberUpdatedState(haptic)
        LaunchedEffect(locked) { if (!locked && !held) knob = Offset.Zero }
        val k by animateOffsetAsState(knob, if (held) snap() else spring(dampingRatio = .55f, stiffness = 700f), label = "knob")
        val p = pal
        Canvas(Modifier.size(size).semantics { contentDescription = "摇杆，推动方向行走" }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val r = this.size.width / 2f
                val reach = r * .62f
                held = true
                if (hapticNow) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                fun set(o: Offset) {
                    val v = Offset(o.x - r, o.y - r) / reach
                    val m = hypot(v.x, v.y)
                    knob = if (m > 1) v / m else v
                    val power = m.coerceAtMost(1f)
                    if (power > .14f) Engine.joy((Math.toDegrees(atan2(v.x.toDouble(), -v.y.toDouble())) + 360) % 360, power.toDouble())
                    else if (!lockedNow) Engine.joy(0.0, 0.0)
                }
                set(down.position); down.consume()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) { c.consume(); break }
                    set(c.position); c.consume()
                }
                held = false
                // locked: keep walking in the direction last chosen
                if (!lockedNow || hypot(knob.x, knob.y) < .14f) { knob = Offset.Zero; Engine.joy(0.0, 0.0) }
            }
        }) {
            val c = center; val r = this.size.minDimension / 2
            drawCircle(p.sunk, r, c)
            drawCircle(p.line, r * .62f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            val power = hypot(k.x, k.y)
            for (i in 0..3) rotate(i * 90f, c) {
                val t = Path().apply { moveTo(c.x, c.y - r + 8.dp.toPx()); lineTo(c.x + 5.dp.toPx(), c.y - r + 14.dp.toPx()); lineTo(c.x - 5.dp.toPx(), c.y - r + 14.dp.toPx()); close() }
                drawPath(t, if (i == 0) p.seal else p.ink3.copy(.55f))
            }
            if (power > .14f) rotate(Math.toDegrees(atan2(k.x.toDouble(), -k.y.toDouble())).toFloat(), c) {
                drawArc(p.live, -90f - 24f, 48f, false, Offset(c.x - r + 2.dp.toPx(), c.y - r + 2.dp.toPx()), androidx.compose.ui.geometry.Size(2 * r - 4.dp.toPx(), 2 * r - 4.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            val at = c + k * (r * .62f)
            drawCircle(Color.Black.copy(.13f), r * .37f, at + Offset(0f, 2.dp.toPx()))
            drawCircle(if (p.dark) Color(0xFF4A5057) else Color.White, r * .36f, at)
            drawCircle(if (locked) p.seal else if (power > .14f) p.live else p.ink3, r * .09f, at)
        }
    }

    /** Pick or search a place without leaving the app underneath. */
    @Composable
    private fun FloatMap(onClose: () -> Unit) {
        val ctl = remember { Engine.live.value.pos.let { MapCtl(svc, Triple(it?.lat ?: 39.9, it?.lng ?: 116.4, 15.0)) } }
        val live by Engine.live.collectAsStateWithLifecycle()
        val prefs by Store.prefs.collectAsStateWithLifecycle()
        val favs by Store.favs.collectAsStateWithLifecycle()
        val recent by Store.recent.collectAsStateWithLifecycle()
        val s = remember { SearchState() }
        var list by remember { mutableStateOf(false) }
        var name by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val kb = LocalSoftwareKeyboardController.current
        val dark = pal.dark
        LaunchedEffect(dark, prefs.satellite) { ctl.look(dark, prefs.satellite) }
        LaunchedEffect(live.pos, live.bearing) { ctl.setMe(live.pos, live.bearing, live.speed > 0) }
        LaunchedEffect(ctl.moving) { if (ctl.moving && ctl.userMoved) name = "" }
        fun goto(p: LL, n: String) { name = n; ctl.goto(p, 16.0); list = false; kb?.hide() }
        fun find() { val c = Parse.plain(s.q); if (c != null) goto(Coord.fromGcj(c), "") else { kb?.hide(); scope.launch { s.run(svc, ctl.center) } } }
        Column(Modifier.padding(8.dp).fillMaxSize().floating(24.dp, 6.dp).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(s.q, { s.q = it; list = true }, "搜地点或坐标", Modifier.weight(1f), KeyboardOptions(imeAction = ImeAction.Search), KeyboardActions(onSearch = { find() }))
                Mini(if (list) Icons.Rounded.Map else Icons.Rounded.Star, if (list) "看地图" else "收藏和最近") { list = !list; kb?.hide() }
                Mini(Icons.Rounded.Close, "关闭") { onClose() }
            }
            Box(Modifier.padding(top = 8.dp).weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
                MapHost(ctl, Modifier.fillMaxSize(), texture = true)
                Canvas(Modifier.align(Alignment.Center).size(26.dp)) {
                    drawCircle(Color.White, 9.dp.toPx()); drawCircle(Color(0xFFD93A25), 6.5.dp.toPx()); drawCircle(Color.White, 2.dp.toPx())
                }
                Txt(ctl.base.credit, T.small.copy(fontSize = T.small.fontSize * .72f), if (dark || ctl.base == Base.SAT) Color.White.copy(.7f) else Color(0xFF50565F), Modifier.align(Alignment.BottomStart).padding(6.dp))
                if (list) LazyColumn(Modifier.fillMaxSize().background(pal.card)) {
                    if (s.loading) item { Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), pal.seal, 2.5.dp) } }
                    if (s.failed) item { PlaceRow(Icons.Rounded.WifiOff, "没连上搜索服务", "点按重试", { find() }) }
                    val f = s.found
                    if (f != null && s.asked == s.q.trim()) { if (f.isEmpty()) item { PlaceRow(Icons.Rounded.SearchOff, "没有找到", "换个更完整的名字", {}) }; items(f) { PlaceRow(Icons.Rounded.Place, it.name, it.detail, { goto(it.p, it.name) }) } }
                    else {
                        items(favs.take(50)) { PlaceRow(Icons.Rounded.Star, it.name, it.group, { goto(it.p, it.name) }) }
                        items(recent.take(30)) { PlaceRow(Icons.Rounded.History, it.name, "", { goto(it.p, it.name) }) }
                    }
                }
            }
            Big(if (name.isBlank()) "传送到这里" else "传送到 $name", Modifier.padding(top = 10.dp).fillMaxWidth(), enabled = !list) {
                val p = ctl.center
                Engine.go(svc, p, name)
                if (name.isBlank()) scope.launch { Net.nameOf(p)?.let { Store.nameRecent(p, it); Engine.rename(p, it) } }
            }
        }
    }
}
