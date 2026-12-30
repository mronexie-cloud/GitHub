package com.zlc.shenxing

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class RouteUi(val pts: List<LL>, val total: Double, val done: Double, val paused: Boolean, val finished: Boolean, val loop: Loop)

data class Live(
    val running: Boolean = false,
    val pos: LL? = null,
    val bearing: Double = 0.0,
    val speed: Double = 0.0,
    val name: String = "",
    val joy: Boolean = false,
    val locked: Boolean = false,
    val route: RouteUi? = null,
    val error: String? = null,
    /** Name of the app that has the real position right now; the simulation is waiting. */
    val yielded: String? = null,
)

/** Single source of truth shared by the app screen, the floating joystick, the notification and the quick tile. */
object Engine {
    private val _live = MutableStateFlow(Live())
    val live: StateFlow<Live> = _live
    val sim = Sim()

    /** True while one of the app's own lists or settings pages is open, so the joystick steps aside. */
    val cover = MutableStateFlow(false)

    fun isMockApp(c: Context): Boolean {
        val m = c.getSystemService(AppOpsManager::class.java)
        return runCatching {
            @Suppress("DEPRECATION")
            m.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }
    fun devOn(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    fun bootCount(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /**
     * Called when the app opens. A simulation cut off without a clean stop (app force-closed) either carries on,
     * so it can be stopped properly, or its leftovers are removed. A phone restart always ends it.
     */
    fun recover(c: Context) {
        if (_live.value.running) return
        if (Store.running && Store.boot == bootCount(c) && isMockApp(c) && resumeLast(c)) return
        Store.running = false
        if (isMockApp(c)) SpoofService.release(c)
    }
    fun canOverlay(c: Context) = Settings.canDrawOverlays(c)

    fun applyPrefs() = synchronized(sim) {
        val p = Store.prefs.value
        sim.cruise = p.speed; sim.wave = p.wave; sim.driftRadius = p.drift
    }

    /** Starts the simulation at [p], or jumps there when it is already on. */
    fun go(c: Context, p: LL, name: String) {
        synchronized(sim) { sim.place(p) }
        applyPrefs()
        Store.lastPoint = p; Store.lastName = name; Store.visit(p, name.ifBlank { Fmt.ll(p, 5) })
        val first = !_live.value.running
        _live.update { it.copy(pos = p, name = name, speed = 0.0, route = null, locked = false, error = null, joy = if (first) Store.prefs.value.autoJoy && canOverlay(c) else it.joy) }
        launch(c)
    }

    fun walk(c: Context, pts: List<LL>, loop: Loop, name: String) {
        val t = Track(pts, loop)
        if (t.pts.size < 2) return
        synchronized(sim) { sim.place(t.pts.first()); sim.follow(t) }
        applyPrefs()
        Store.lastPoint = t.pts.first(); Store.lastName = name
        val first = !_live.value.running
        _live.update { it.copy(pos = t.pts.first(), name = name, locked = false, error = null, joy = if (first) Store.prefs.value.autoJoy && canOverlay(c) else it.joy,
            route = RouteUi(t.pts, t.length, 0.0, paused = false, finished = false, loop = loop)) }
        launch(c)
    }

    /** Resume where the last session ended (quick tile, or after the system killed the service). */
    fun resumeLast(c: Context): Boolean {
        val p = Store.lastPoint ?: return false
        go(c, p, Store.lastName)
        return true
    }

    private fun launch(c: Context) {
        c.startForegroundService(Intent(c, SpoofService::class.java).setAction(SpoofService.START))
    }

    fun stop(c: Context) {
        if (_live.value.running) c.startService(Intent(c, SpoofService::class.java).setAction(SpoofService.STOP))
    }

    /** Carry on without waiting, after the chosen app was left. */
    fun resumeNow(c: Context) { if (_live.value.running) c.startService(Intent(c, SpoofService::class.java).setAction(SpoofService.RESUME)) }

    fun joy(deg: Double, power: Double) = synchronized(sim) { sim.joy(deg, power) }
    fun lock(on: Boolean) { _live.update { it.copy(locked = on) }; if (!on) joy(0.0, 0.0) }
    fun showJoy(on: Boolean) { if (!on) lock(false); _live.update { it.copy(joy = on) } }
    fun pause(on: Boolean) {
        if (_live.value.locked) lock(false)
        synchronized(sim) { sim.paused = on }; publish()
    }
    fun endRoute() { synchronized(sim) { sim.endRoute() }; publish() }
    fun clearError() = _live.update { it.copy(error = null) }
    fun rename(p: LL, name: String) { if (_live.value.pos?.let { Geo.dist(it, p) < 1 } == true) _live.update { it.copy(name = name) } }

    internal fun started() = _live.update { it.copy(running = true) }
    internal fun stopped(error: String? = null) {
        synchronized(sim) { sim.endRoute(); sim.joy(0.0, 0.0) }
        _live.update { it.copy(running = false, joy = false, locked = false, route = null, speed = 0.0, error = error, yielded = null) }
    }

    internal fun yieldTo(app: String?) {
        if (app != null) lock(false)
        _live.update { it.copy(yielded = app, speed = if (app != null) 0.0 else it.speed) }
    }

    internal fun publish() = synchronized(sim) {
        val t = sim.track
        val r = if (t == null) null else RouteUi(t.pts, t.length, sim.done, sim.paused, sim.finished, t.loop)
        _live.update { it.copy(pos = sim.pos, bearing = sim.bearing, speed = if (it.yielded != null) 0.0 else sim.speed, route = r) }
    }
}
