package com.zlc.shenxing

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class Screen { HOME, SEARCH, LIBRARY, SETTINGS, SETUP, REAL }
enum class Tab(val label: String) { SPOT("定点"), ROUTE("路线") }

/** What the main window is showing. Lives as long as the activity. */
class AppState(private val ctx: Context, private val scope: CoroutineScope) {
    val context get() = ctx
    val ctl: MapCtl
    var screen by mutableStateOf(if (Store.prefs.value.agreed) Screen.HOME else Screen.SETUP)
    var tab by mutableStateOf(Tab.SPOT)
    var follow by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf<String?>(null); private set

    /** Name of the place under the pin; null while unknown. */
    var pinName by mutableStateOf<String?>(null); private set
    var naming by mutableStateOf(false); private set
    private var nameJob: Job? = null
    private var toastJob: Job? = null

    // ---- route being drawn
    val stops = mutableStateListOf<LL>()
    private val legs = mutableStateListOf<List<LL>>()
    var snap by mutableStateOf(true)
    var loop by mutableStateOf(Loop.ONCE)
    var roading by mutableStateOf(0); private set
    var routeName by mutableStateOf<String?>(null)
    val path: List<LL> by derivedStateOf { if (legs.isEmpty()) stops.toList() else legs.flatten() }

    init {
        val c = Store.camera
        val p = Store.lastPoint
        ctl = MapCtl(ctx, c ?: if (p != null) Triple(p.lat, p.lng, 15.0) else Triple(39.90733, 116.39108, 12.0))
        if (Engine.live.value.running || Store.running) { follow = true; (Engine.live.value.pos ?: p)?.let { ctl.goto(it, 16.0) } }
        ctl.onTap = { p ->
            if (Engine.live.value.route == null && tab == Tab.ROUTE) addStop(p)
            else { follow = false; ctl.nudge(p); name(p) }
        }
        ctl.onUserMove = { follow = false }
        if (!follow) name(ctl.center)
    }

    fun say(s: String) {
        toast = s
        toastJob?.cancel()
        toastJob = scope.launch { delay(2600); toast = null }
    }

    fun settled() {
        Store.camera = Triple(ctl.center.lat, ctl.center.lng, ctl.zoom)
        if (ctl.userMoved && !follow) name(ctl.center)
    }

    fun nameHere() { if (pinName == null && !naming) name(ctl.center) }

    private fun name(p: LL) {
        nameJob?.cancel()
        val fav = Store.favAt(p)
        pinName = fav?.name
        if (fav != null || ctl.zoom < 10) { naming = false; return }
        naming = true
        nameJob = scope.launch {
            delay(900) // one lookup per pause, as the free map service asks
            pinName = Net.nameOf(p); naming = false
        }
    }

    fun show(p: LL, name: String?, zoom: Double = 16.0) {
        nameJob?.cancel(); naming = false
        follow = false
        ctl.goto(p, zoom.coerceAtLeast(ctl.zoom.coerceAtMost(17.0)))
        if (name.isNullOrBlank()) name(p) else pinName = name
        screen = Screen.HOME
    }

    // ---- simulation

    private fun ready(): Boolean {
        if (Engine.isMockApp(ctx)) return true
        screen = Screen.SETUP
        return false
    }

    fun startHere(p: LL = ctl.center, name: String? = pinName) {
        if (!ready()) return
        Engine.go(ctx, p, name ?: "")
        follow = true
        ctl.goto(p, 16.0.coerceAtLeast(ctl.zoom))
        if (name == null) scope.launch { Net.nameOf(p)?.let { Store.nameRecent(p, it); Engine.rename(p, it) } }
    }

    fun toggleJoy() {
        val l = Engine.live.value
        if (l.joy) { Engine.showJoy(false); return }
        if (!Engine.canOverlay(ctx)) { askOverlay(); return }
        Engine.showJoy(true)
    }

    fun askOverlay() {
        say("请打开「显示在其他应用上层」，摇杆才能出现")
        open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
    }

    fun open(vararg tries: Intent) {
        for (i in tries) if (runCatching { ctx.startActivity(i) }.isSuccess) return
        say("打不开这个设置页，请在系统设置里手动查找")
    }

    // ---- route drawing

    fun addStop(p: LL = ctl.center) {
        val prev = stops.lastOrNull()
        if (prev != null && Geo.dist(prev, p) < 2) return
        routeName = null
        stops += p
        if (prev == null) return
        if (!snap) { legs += listOf(prev, p); return }
        val at = legs.size
        legs += listOf(prev, p) // straight at once, replaced when the road answer arrives
        roading++
        scope.launch {
            val r = runCatching { Net.roads(listOf(prev, p), Store.prefs.value.gait) }.getOrNull()
            roading--
            if (legs.getOrNull(at) != listOf(prev, p)) return@launch
            if (r != null && r.size > 1) legs[at] = r else say("这一段没找到道路，先用直线")
        }
    }

    fun undoStop() { if (stops.isNotEmpty()) { stops.removeAt(stops.lastIndex); if (legs.isNotEmpty()) legs.removeAt(legs.lastIndex); routeName = null } }
    fun clearRoute() { stops.clear(); legs.clear(); routeName = null }

    fun loadRoute(name: String, pts: List<LL>, l: Loop) {
        stops.clear(); legs.clear()
        stops += pts.first(); stops += pts.last(); legs += pts
        loop = l; routeName = name; tab = Tab.ROUTE; follow = false; screen = Screen.HOME
    }

    fun startRoute() {
        if (!ready()) return
        val pts = path
        if (pts.size < 2) return
        scope.launch {
            var full = pts
            if (loop == Loop.RING && snap && Geo.dist(pts.first(), pts.last()) > 15) {
                busy = "正在补上回到起点的路"
                runCatching { Net.roads(listOf(pts.last(), pts.first()), Store.prefs.value.gait) }.getOrNull()?.let { full = pts + it }
                busy = null
            }
            Engine.walk(ctx, full, loop, routeName ?: "自定义路线")
            follow = true
            ctl.goto(full.first(), 16.0.coerceAtLeast(ctl.zoom))
        }
    }

    // ---- real position

    @SuppressLint("MissingPermission")
    fun goReal() {
        scope.launch {
            busy = "正在获取真实位置"
            val lm = ctx.getSystemService(LocationManager::class.java)
            val names = buildList { if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER); add(LocationManager.NETWORK_PROVIDER); add(LocationManager.GPS_PROVIDER) }
                .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            var l: Location? = null
            for (n in names) {
                l = withTimeoutOrNull(7000) { one(lm, n) }
                if (l != null) break
            }
            if (l == null) l = names.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
            busy = null
            if (l == null) say(if (names.isEmpty()) "请先打开手机的定位开关" else "暂时拿不到真实位置，到窗边再试一次")
            else show(LL(l.latitude, l.longitude), null, 16.0)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun one(lm: LocationManager, n: String): Location? = suspendCancellableCoroutine { k ->
        val s = CancellationSignal()
        k.invokeOnCancellation { s.cancel() }
        try {
            if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(n, s, ctx.mainExecutor) { if (k.isActive) k.resume(it) }
            else @Suppress("DEPRECATION") lm.requestSingleUpdate(n, { if (k.isActive) k.resume(it) }, ctx.mainLooper)
        } catch (e: Exception) { if (k.isActive) k.resume(null) }
    }

    // ---- text coming in from the clipboard, a share or a geo: link

    fun incoming(text: String) {
        tab = Tab.SPOT
        val plain = Parse.plain(text)
        if (plain != null) { coordText = text.trim(); return }
        val u = if (text.startsWith("geo:")) text else Parse.url(text)
        if (u == null) { say("没有认出坐标或地图链接"); return }
        scope.launch {
            busy = "正在识别地图链接"
            val h = runCatching { Net.expand(u) }.getOrNull()
            busy = null
            if (h == null) { say("这个链接里没有找到坐标"); return@launch }
            val label = h.name ?: Regex("[【\\[]([^】\\]]{2,30})[】\\]]").find(text)?.groupValues?.get(1)
            show(Coord.toWgs(h.p, h.datum ?: Datum.GCJ), label)
        }
    }

    /** Non-null while the coordinate sheet is open. */
    var coordText by mutableStateOf<String?>(null)
    var copyFor by mutableStateOf<LL?>(null)

    fun clip(): String? = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
    fun copy(s: String) {
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("坐标", s))
        if (Build.VERSION.SDK_INT < 33) say("已复制")
    }
}
