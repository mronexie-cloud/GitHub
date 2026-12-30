package com.zlc.shenxing

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun Root(a: AppState) {
    val slide = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 1f, stiffness = 420f)
    Box(Modifier.fillMaxSize().background(pal.page)) {
        Home(a)
        for (s in listOf(Screen.LIBRARY, Screen.SETTINGS, Screen.SETUP, Screen.REAL)) AnimatedVisibility(a.screen == s, enter = slideInHorizontally(slide) { it }, exit = slideOutHorizontally(slide) { it }) {
            Box(Modifier.fillMaxSize().background(pal.page)) {
                when (s) { Screen.LIBRARY -> LibraryScreen(a); Screen.SETTINGS -> SettingsScreen(a); Screen.REAL -> RealAppsScreen(a); else -> SetupScreen(a) }
            }
        }
        AnimatedVisibility(a.screen == Screen.SEARCH, enter = fadeIn(tween(160)), exit = fadeOut(tween(140))) { SearchScreen(a) }
        BackHandler(a.screen != Screen.HOME) { a.screen = if (a.screen == Screen.REAL) Screen.SETTINGS else Screen.HOME }
        CoordSheet(a)
        CopySheet(a)
        val cover = a.screen != Screen.HOME || a.coordText != null || a.copyFor != null
        androidx.lifecycle.compose.LifecycleResumeEffect(cover) { Engine.cover.value = cover; onPauseOrDispose { Engine.cover.value = false } }
        Notice(a)
    }
}

@Composable
private fun BoxScope.Notice(a: AppState) {
    val text = a.busy ?: a.toast
    var shown by remember { mutableStateOf("") }
    if (text != null) shown = text
    AnimatedVisibility(text != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 74.dp, start = 24.dp, end = 24.dp),
        enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
        Row(Modifier.background(Color(0xF21A1D22), RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            if (a.busy != null) { CircularProgressIndicator(Modifier.size(15.dp), Color.White, 2.dp); Spacer(Modifier.width(10.dp)) }
            Txt(shown, T.small, Color.White)
        }
    }
}

@Composable
private fun Home(a: AppState) {
    val live by Engine.live.collectAsStateWithLifecycle()
    val prefs by Store.prefs.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val view = LocalView.current
    val dens = LocalDensity.current
    val dark = pal.dark
    var cardH by remember { mutableStateOf(0) }

    val askNote = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) a.goReal() else a.say("没有定位权限，无法显示真实位置")
    }

    LaunchedEffect(dark, prefs.satellite) { a.ctl.look(dark, prefs.satellite) }
    LaunchedEffect(a.ctl.moving) { if (!a.ctl.moving) a.settled() }
    LaunchedEffect(live.pos, live.bearing, live.running) { a.ctl.setMe(if (live.running) live.pos else null, live.bearing, live.speed > 0 || live.bearing != 0.0) }
    LaunchedEffect(live.pos, a.follow) { val p = live.pos; if (a.follow && live.running && live.speed > 0 && p != null) a.ctl.glide(p) }
    val running = live.route
    LaunchedEffect(running?.pts, a.tab, a.stops.size, a.path.size, a.roading) {
        if (running != null) a.ctl.setLine(running.pts, listOf(running.pts.first(), running.pts.last()))
        else if (a.tab == Tab.ROUTE) a.ctl.setLine(a.path, a.stops.toList())
        else a.ctl.setLine(emptyList(), emptyList())
    }
    LaunchedEffect(live.error) { live.error?.let { a.say(it); if (it == SpoofService.NOT_MOCK) a.screen = Screen.SETUP; Engine.clearError() } }
    LaunchedEffect(live.running) {
        if (!live.running) a.nameHere()
        else {
            if (prefs.realApps.isNotEmpty() && !FrontApps.allowed(ctx)) a.say("「用真实位置的应用」还没开权限，暂时不起作用")
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) askNote.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // a loaded route is shown whole
    LaunchedEffect(a.routeName) {
        if (a.routeName != null && a.path.size > 1) with(dens) { a.ctl.fit(a.path, 130.dp.roundToPx(), cardH + 40.dp.roundToPx(), 48.dp.roundToPx()) }
    }

    Box(Modifier.fillMaxSize()) {
        MapHost(a.ctl, Modifier.fillMaxSize())
        val pin = !(live.running && a.follow) && live.route == null
        AnimatedVisibility(pin, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) { Pin(a.ctl.moving, a.tab == Tab.ROUTE) }

        Column(Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().height(54.dp).floating(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).fillMaxHeight().press { a.screen = Screen.SEARCH }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ico(Icons.Rounded.Search, null, pal.ink2)
                    Spacer(Modifier.width(10.dp))
                    Txt("搜地点，或粘贴坐标、链接", T.body, pal.ink2, lines = 1)
                }
                Box(Modifier.size(48.dp).press(label = "收藏与记录") { a.screen = Screen.LIBRARY }, Alignment.Center) { Ico(Icons.Rounded.Bookmarks, "收藏与记录", size = 21.dp) }
                Box(Modifier.size(48.dp).press(label = "设置") { a.screen = Screen.SETTINGS }, Alignment.Center) { Ico(Icons.Rounded.Settings, "设置") }
                Spacer(Modifier.width(4.dp))
            }
            AnimatedVisibility(live.running && live.yielded != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(Modifier.padding(top = 8.dp).height(42.dp).floating(21.dp, 6.dp).padding(start = 15.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ico(Icons.Rounded.PauseCircle, null, pal.seal, 18.dp)
                    Spacer(Modifier.width(7.dp))
                    Txt("已暂停，${live.yielded ?: "指定应用"}用真实位置", T.small.copy(fontWeight = T.bold.fontWeight), pal.ink, Modifier.weight(1f, false), 1)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.height(32.dp).press { Engine.resumeNow(ctx) }.background(pal.main, CircleShape).padding(horizontal = 13.dp), Alignment.Center) { Txt("继续", T.small.copy(fontWeight = T.bold.fontWeight), pal.onMain) }
                }
            }
            // only needed when the card below is talking about another place
            AnimatedVisibility(live.running && !a.follow && live.yielded == null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(Modifier.padding(top = 8.dp).height(38.dp).press { a.follow = true; live.pos?.let { a.ctl.goto(it, 16.0.coerceAtLeast(a.ctl.zoom)) } }.floating(19.dp, 6.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pulse()
                    Spacer(Modifier.width(8.dp))
                    Txt("正在模拟  " + live.name.ifBlank { live.pos?.let { Fmt.ll(it, 4) } ?: "" }, T.small.copy(fontWeight = T.bold.fontWeight), pal.live, Modifier.widthIn(max = 260.dp), 1)
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                Txt(a.ctl.base.credit, T.small.copy(fontSize = T.small.fontSize * .8f), if (dark || a.ctl.base == Base.SAT) Color.White.copy(.75f) else Color(0xFF50565F), Modifier.weight(1f).padding(start = 6.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.width(46.dp).floating(15.dp, 6.dp)) {
                        MapBtn(Icons.Rounded.Add, "放大") { a.ctl.zoomBy(1.0) }
                        MapBtn(Icons.Rounded.Remove, "缩小") { a.ctl.zoomBy(-1.0) }
                    }
                    Column(Modifier.width(46.dp).floating(15.dp, 6.dp)) {
                        MapBtn(if (prefs.satellite) Icons.Rounded.Map else Icons.Rounded.SatelliteAlt, if (prefs.satellite) "切换到街道图" else "切换到卫星图") {
                            Store.set { it.copy(satellite = !it.satellite) }
                            if (!prefs.satellite && !Coord.shifted(a.ctl.center)) a.say("卫星图只覆盖国内，海外继续用街道图")
                        }
                        MapBtn(Icons.Rounded.MyLocation, if (live.running) "回到模拟位置" else "回到真实位置") {
                            if (live.running) { a.follow = true; live.pos?.let { a.ctl.goto(it, 16.0.coerceAtLeast(a.ctl.zoom)) } }
                            else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) a.goReal()
                            else askLoc.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().onSizeChanged { cardH = it.height }.floating(26.dp, 14.dp).padding(14.dp).animateContentSize(spring(dampingRatio = 1f, stiffness = 500f))) {
                if (live.route != null) RunningRoute(a, live, prefs)
                else {
                    Segments(Tab.entries.map { it.label }, a.tab.ordinal, Modifier.fillMaxWidth()) { a.tab = Tab.entries[it] }
                    Spacer(Modifier.height(14.dp))
                    if (a.tab == Tab.SPOT) Spot(a, live) else Draw(a, live, prefs)
                }
            }
        }
    }
}

@Composable
private fun MapBtn(i: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(46.dp).press(label = label, onClick = onClick), Alignment.Center) { Ico(i, label) }

@Composable
fun Pulse() {
    val t = rememberInfiniteTransition(label = "p")
    val s by t.animateFloat(.35f, 1f, infiniteRepeatable(tween(1300, easing = LinearOutSlowInEasing)), label = "p")
    val c = pal.live
    Canvas(Modifier.size(14.dp)) { drawCircle(c.copy(alpha = (1 - s) * .55f), size.minDimension / 2 * s); drawCircle(c, size.minDimension * .25f) }
}

/** The pin whose tip marks the exact middle of the map. Lifts while the map is moving. */
@Composable
private fun Pin(moving: Boolean, route: Boolean) {
    val lift by animateFloatAsState(if (moving) 1f else 0f, spring(dampingRatio = .5f, stiffness = 600f), label = "lift")
    val c = pal.seal
    Canvas(Modifier.size(44.dp, 104.dp)) {
        val tip = Offset(size.width / 2, size.height / 2)
        drawOval(Color.Black.copy(.26f - .1f * lift), Offset(tip.x - 7.dp.toPx(), tip.y - 2.5.dp.toPx()), Size(14.dp.toPx(), 5.dp.toPx()))
        val up = 9.dp.toPx() * lift
        val r = 16.dp.toPx(); val cy = tip.y - 31.dp.toPx() - up
        val p = Path().apply {
            moveTo(tip.x, tip.y - up)
            cubicTo(tip.x - r * .35f, tip.y - 9.dp.toPx() - up, tip.x - r, cy + r * .8f, tip.x - r, cy)
            arcTo(androidx.compose.ui.geometry.Rect(tip.x - r, cy - r, tip.x + r, cy + r), 180f, 180f, false)
            cubicTo(tip.x + r, cy + r * .8f, tip.x + r * .35f, tip.y - 9.dp.toPx() - up, tip.x, tip.y - up)
            close()
        }
        drawPath(p, c)
        drawPath(p, Color.White, style = Stroke(1.5.dp.toPx()))
        if (route) {
            val w = 2.6.dp.toPx(); val l = 5.5.dp.toPx()
            drawLine(Color.White, Offset(tip.x - l, cy), Offset(tip.x + l, cy), w, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(Color.White, Offset(tip.x, cy - l), Offset(tip.x, cy + l), w, androidx.compose.ui.graphics.StrokeCap.Round)
        } else drawCircle(Color.White, 5.8.dp.toPx(), Offset(tip.x, cy))
    }
}

@Composable
private fun Spot(a: AppState, live: Live) {
    val favs by Store.favs.collectAsStateWithLifecycle()
    val prefs by Store.prefs.collectAsStateWithLifecycle()
    val here = live.running && a.follow
    val p = if (here) live.pos ?: a.ctl.center else a.ctl.center
    val name = if (here) live.name.ifBlank { "模拟位置" } else a.pinName ?: if (a.naming || a.ctl.moving) "正在查地名…" else "地图上的位置"
    val fav = Store.favAt(p, favs)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (here && live.yielded == null) { Pulse(); Spacer(Modifier.width(7.dp)) }
                Txt(name, T.title, lines = 1)
            }
            Row(Modifier.padding(top = 2.dp).press(label = "复制坐标") { a.copyFor = p }.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(Fmt.ll(Coord.fromWgs(p, prefs.copyDatum)), T.num, pal.ink2, lines = 1)
                Spacer(Modifier.width(6.dp))
                Ico(Icons.Rounded.ContentCopy, "复制坐标", pal.ink3, 14.dp)
                if (here && live.speed > 0) { Spacer(Modifier.width(10.dp)); Txt("${Fmt.kmh(live.speed)} km/h", T.num, pal.live) }
            }
        }
        Square(if (fav != null) Icons.Rounded.Star else Icons.Rounded.StarOutline, if (fav != null) "取消收藏" else "收藏", on = fav != null) {
            if (fav != null) { Store.delFav(fav.id); a.say("已取消收藏") }
            else { Store.addFav(p, (if (here) live.name else a.pinName).orEmpty().ifBlank { Fmt.ll(p, 5) }); a.say("已收藏") }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            !live.running -> Big("开始模拟", Modifier.weight(1f), Icons.Rounded.PlayArrow, enabled = !a.ctl.moving) { a.startHere() }
            here -> Big("停止模拟", Modifier.weight(1f), Icons.Rounded.Stop, pal.sealSoft, pal.seal) { Engine.stop(a.context) }
            else -> Big("传送到这里", Modifier.weight(1f), Icons.Rounded.Place, enabled = !a.ctl.moving) { a.startHere() }
        }
        if (live.running) Square(Icons.Rounded.SportsEsports, if (live.joy) "收起摇杆" else "显示摇杆", on = live.joy) { a.toggleJoy() }
        if (live.running && !here) Square(Icons.Rounded.Stop, "停止模拟", tint = pal.seal) { Engine.stop(a.context) }
    }
}

@Composable
private fun Draw(a: AppState, live: Live, prefs: Prefs) {
    var naming by remember { mutableStateOf(false) }
    val path = a.path
    val len = remember(path, a.loop) { if (path.size > 1) Track(path, a.loop).length else 0.0 }
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(when { a.routeName != null -> a.routeName!!; a.stops.isEmpty() -> "点地图放起点"; a.stops.size == 1 -> "再点一处"; else -> "${a.stops.size} 个途经点" }, T.title, lines = 1)
            Txt(if (len > 0) "${Fmt.dist(len)}，${Prefs.GAITS[prefs.gait]}约 ${Fmt.time(len / prefs.speed)}" + if (a.loop != Loop.ONCE) " 一趟" else "" else "也可以拖动地图，对准后点「加点」", T.num, pal.ink2, Modifier.padding(top = 3.dp), 1)
        }
        if (a.roading > 0) CircularProgressIndicator(Modifier.size(20.dp), pal.seal, 2.5.dp)
        else if (path.size > 1) Chip("保存", icon = Icons.Rounded.BookmarkAdd) { naming = true }
    }
    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("沿道路", a.snap, Icons.Rounded.Route) { a.snap = !a.snap }
        Chip(a.loop.label, a.loop != Loop.ONCE, Icons.Rounded.Repeat) { a.loop = Loop.entries[(a.loop.ordinal + 1) % 3] }
        Chip("${Prefs.GAITS[prefs.gait]} ${Fmt.kmh(prefs.speed)}", false, GAIT_ICONS[prefs.gait]) { Store.set { it.copy(gait = (it.gait + 1) % 4) } }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.height(52.dp).press(onClick = { a.addStop() }).background(pal.sealSoft, RoundedCornerShape(16.dp)).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Ico(Icons.Rounded.Add, null, pal.seal, 20.dp); Spacer(Modifier.width(4.dp)); Txt("加点", T.bold, pal.seal)
        }
        Square(Icons.AutoMirrored.Rounded.Undo, "撤销一个点", enabled = a.stops.isNotEmpty()) { a.undoStop() }
        Square(Icons.Rounded.DeleteOutline, "清空路线", enabled = a.stops.isNotEmpty()) { a.clearRoute() }
        Big("开始", Modifier.weight(1f), Icons.Rounded.PlayArrow, enabled = path.size > 1 && a.roading == 0 && a.busy == null) { a.startRoute() }
    }
    if (naming) NameDialog("保存路线", a.routeName ?: "", null, { naming = false }) { n, _ -> Store.addRoute(n, path, a.loop); a.say("已存到「路线」"); naming = false }
}

@Composable
private fun RunningRoute(a: AppState, live: Live, prefs: Prefs) {
    val r = live.route ?: return
    val part = when (r.loop) {
        Loop.ONCE -> r.done / r.total
        Loop.RING -> (r.done % r.total) / r.total
        Loop.BACK -> (r.done % (2 * r.total)).let { if (it > r.total) 2 * r.total - it else it } / r.total
    }.toFloat().coerceIn(0f, 1f)
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!r.paused && !r.finished && live.yielded == null) { Pulse(); Spacer(Modifier.width(7.dp)) }
                Txt(when { r.finished -> "已走完，停在终点"; r.paused -> "已暂停"; else -> live.name.ifBlank { "沿路线行走" } }, T.title, lines = 1)
            }
            val left = if (r.loop == Loop.ONCE) "还剩 ${Fmt.dist(r.total - r.done)}，约 ${Fmt.time((r.total - r.done) / prefs.speed)}" else "已走 ${Fmt.dist(r.done)}，第 ${(r.done / r.total / if (r.loop == Loop.BACK) 2 else 1).toInt() + 1} 圈"
            Txt(if (r.finished) "全程 ${Fmt.dist(r.total)}" else left, T.num, pal.ink2, Modifier.padding(top = 3.dp), 1)
        }
        Txt("${Fmt.kmh(live.speed)} km/h", T.bold.copy(fontFeatureSettings = "tnum"), if (live.speed > 0) pal.live else pal.ink3)
    }
    Box(Modifier.padding(vertical = 14.dp, horizontal = 4.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(pal.sunk)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(pal.live, CircleShape))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Prefs.GAITS.forEachIndexed { i, g -> Chip(g, prefs.gait == i, modifier = Modifier.weight(1f)) { Store.set { it.copy(gait = i) } } }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (r.finished) Big("完成", Modifier.weight(1f), Icons.Rounded.Check) { Engine.endRoute(); a.follow = true }
        else Big(if (r.paused) "继续" else "暂停", Modifier.weight(1f), if (r.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause) { Engine.pause(!r.paused) }
        Square(Icons.Rounded.SportsEsports, if (live.joy) "收起摇杆" else "显示摇杆", on = live.joy) { a.toggleJoy() }
        if (!r.finished) Square(Icons.Rounded.WrongLocation, "结束路线，停在当前位置") { Engine.endRoute(); a.follow = true; a.say("路线已结束，仍停在当前位置") }
        Square(Icons.Rounded.Stop, "停止模拟", tint = pal.seal) { Engine.stop(a.context) }
    }
}
