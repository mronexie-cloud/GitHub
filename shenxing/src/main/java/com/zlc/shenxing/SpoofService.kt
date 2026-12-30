package com.zlc.shenxing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Feeds Android's official test providers (Developer options > mock location app). */
class SpoofService : Service() {
    companion object {
        const val START = "start"; const val STOP = "stop"; const val JOY = "joy"; const val PAUSE = "pause"; const val RESUME = "resume"
        private const val TICK = 200L
        private const val CH = "run"
        private const val ID = 7
        const val NOT_MOCK = "还没有把「神行定位」设为模拟位置应用"

        /** Hands every location source back to the system. Safe to call when nothing is mocked. */
        fun release(c: Context) {
            val lm = c.getSystemService(LocationManager::class.java)
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")) runCatching { lm.removeTestProvider(p) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var lm: LocationManager
    private lateinit var power: PowerManager
    private lateinit var thread: HandlerThread
    private lateinit var h: Handler
    private lateinit var overlay: Overlay
    private var wake: PowerManager.WakeLock? = null
    private var active = emptyList<String>()
    @Volatile private var on = false
    /** Held while fixes are written and while sources are handed back, so a late write can't re-create one. */
    private val gate = Any()
    private var last = 0L
    private val guard = Guard()
    private lateinit var front: FrontApps
    /** Package that has the real position now. Only touched from [begin] and the simulation thread. */
    private var away: String? = null
    @Volatile private var ticks = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(LocationManager::class.java)
        power = getSystemService(PowerManager::class.java)
        thread = HandlerThread("sim").apply { start() }
        h = Handler(thread.looper)
        overlay = Overlay(this)
        front = FrontApps(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CH, "模拟状态", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        scope.launch { Engine.live.map { it.running && it.joy && it.yielded == null }.distinctUntilChanged().collect { overlay.show(it) } }
        // the notification only changes when the text would; never once per tick
        scope.launch { Engine.live.map { listOf(it.running, it.name, it.joy, it.route != null, it.route?.paused, it.route?.finished, it.yielded) }.distinctUntilChanged().collect { if (on) getSystemService(NotificationManager::class.java).notify(ID, note()) } }
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            STOP -> { finish(null); return START_NOT_STICKY }
            JOY -> { if (on) Engine.showJoy(!Engine.live.value.joy) else stopSelf(); return START_STICKY }
            RESUME -> { if (on) carryOn() else stopSelf(); return START_STICKY }
            PAUSE -> { if (on) Engine.pause(!(Engine.live.value.route?.paused ?: false)) else stopSelf(); return START_STICKY }
        }
        if (!foreground()) { finish("系统没有允许后台运行，请打开 App 再试"); return START_NOT_STICKY }
        if (i == null) { // restarted by the system
            val p = Store.lastPoint
            if (!Store.running || p == null) { finish(null); return START_NOT_STICKY }
            Engine.go(this, p, Store.lastName)
            return START_STICKY
        }
        if (!on) begin() else carryOn() // jumped: report the new place on the next tick
        return if (on) START_STICKY else START_NOT_STICKY
    }

    private fun foreground() = try {
        ServiceCompat.startForeground(this, ID, note(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        true
    } catch (e: Exception) { false }

    private fun carryOn() { ticks = 0; h.post { guard.skip(Store.prefs.value.realApps) } }

    private fun look(): String? {
        val chosen = Store.prefs.value.realApps
        if (chosen.isEmpty() || !FrontApps.allowed(this)) { guard.clear(); return null }
        return guard.step(front.poll(chosen), SystemClock.elapsedRealtime(), chosen)
    }

    private fun begin() {
        if (!Engine.isMockApp(this)) { finish(NOT_MOCK); return }
        away = look()
        val error = if (away == null) synchronized(gate) { attach() } else { release(this); null }
        if (error != null) { finish(error); return }
        on = true
        Store.running = true
        Store.boot = Engine.bootCount(this)
        wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shenxing:sim").apply { setReferenceCounted(false); acquire() }
        last = SystemClock.elapsedRealtime()
        Engine.yieldTo(away?.let { FrontApps.label(this, it) })
        Engine.started()
        h.post(loop)
    }

    /** Takes over the location sources. Returns what went wrong, or null. Call with [gate] held. */
    private fun attach(): String? {
        val list = buildList {
            add(LocationManager.GPS_PROVIDER); add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        }
        active = list.filter { p ->
            runCatching { lm.removeTestProvider(p) }
            try { addProvider(p); lm.setTestProviderEnabled(p, true); true }
            catch (e: SecurityException) { return NOT_MOCK }
            catch (e: IllegalArgumentException) { false }
        }
        return if (LocationManager.GPS_PROVIDER in active) null else "系统拒绝了模拟定位，请重启手机后再试"
    }

    /** Hands the sources back when a chosen app opens, takes them again after it was left. */
    private fun turn(to: String?) {
        if (to == away) return
        val was = away
        away = to
        if (to != null) synchronized(gate) { release(this); active = emptyList() }
        else if (was != null) {
            val error = synchronized(gate) { if (!on) return; attach() }
            if (error != null) { scope.launch { finish(error) }; return }
            ticks = 0
        }
        Engine.yieldTo(to?.let { FrontApps.label(this, it) })
    }

    private fun addProvider(p: String) {
        val gps = p == LocationManager.GPS_PROVIDER
        if (Build.VERSION.SDK_INT >= 31) lm.addTestProvider(p, ProviderProperties.Builder()
            .setHasSatelliteRequirement(gps).setHasNetworkRequirement(!gps)
            .setHasAltitudeSupport(true).setHasSpeedSupport(true).setHasBearingSupport(true)
            .setPowerUsage(ProviderProperties.POWER_USAGE_LOW).setAccuracy(ProviderProperties.ACCURACY_FINE).build())
        else @Suppress("DEPRECATION") lm.addTestProvider(p, !gps, gps, false, false, true, true, true, 1, 1)
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!on) return
            val now = SystemClock.elapsedRealtime()
            val dt = ((now - last) / 1000.0).coerceIn(0.0, 2.0)
            last = now
            // quick while someone is using the phone, rare while the screen is off
            if (ticks % 15 == 0 || power.isInteractive) turn(look())
            if (away != null) { ticks++; h.postDelayed(this, TICK); return } // the walk waits where it is
            val moving: Boolean; val p: LL; val br: Double; val sp: Double
            synchronized(Engine.sim) {
                Engine.sim.step(dt)
                p = Engine.sim.reported(); br = Engine.sim.bearing; sp = Engine.sim.speed; moving = sp > 0
            }
            // five fixes a second while moving, one a second while standing still
            if (moving || ticks % 5 == 0) push(p, br, sp)
            if (moving || ticks % 5 == 0) Engine.publish()
            if (ticks % 25 == 0) Store.lastPoint = Engine.sim.pos
            ticks++
            h.postDelayed(this, TICK)
        }
    }

    private fun push(p: LL, br: Double, sp: Double) = synchronized(gate) {
        if (!on) return
        val pr = Store.prefs.value
        for (name in active) {
            val l = Location(name).apply {
                latitude = p.lat; longitude = p.lng; altitude = pr.altitude
                accuracy = pr.accuracy.toFloat(); bearing = br.toFloat(); speed = sp.toFloat()
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                verticalAccuracyMeters = 3f; bearingAccuracyDegrees = 5f; speedAccuracyMetersPerSecond = 0.3f
                extras = Bundle().apply { putInt("satellites", 12) }
            }
            try { lm.setTestProviderLocation(name, l) }
            catch (e: SecurityException) { h.post { scope.launch { finish(NOT_MOCK) } }; return }
            catch (e: IllegalArgumentException) { runCatching { addProvider(name); lm.setTestProviderEnabled(name, true) } }
        }
    }

    private fun finish(error: String?) {
        on = false
        h.removeCallbacks(loop)
        synchronized(gate) { release(this); active = emptyList() }
        Store.running = false
        wake?.release(); wake = null
        overlay.show(false)
        Engine.stopped(error)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        val keep = Store.running // killed by the system: leave the flag so START_STICKY can pick up again
        if (on) { finish(null); Store.running = keep }
        overlay.show(false)
        thread.quitSafely()
        scope.cancel()
        super.onDestroy()
    }

    private fun note(): Notification {
        val s = Engine.live.value
        fun act(a: String, n: Int) = PendingIntent.getService(this, n, Intent(this, SpoofService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val r = s.route
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_tile).setColor(0xFFD93A25.toInt())
            .setContentTitle(when { s.yielded != null -> "模拟已暂停，正在用真实位置"; r?.finished == true -> "路线已走完"; r?.paused == true -> "路线已暂停"; r != null -> "正在沿路线行走"; else -> "正在模拟定位" })
            .setContentText(if (s.yielded != null) "「${s.yielded}」在使用，离开后自动继续" else s.name.ifBlank { "点按打开神行定位" })
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "停止", act(STOP, 1))
            .apply { if (r != null && !r.finished && s.yielded == null) addAction(0, if (r.paused) "继续" else "暂停", act(PAUSE, 2)) }
            .apply { if (s.yielded == null) addAction(0, if (s.joy) "收起摇杆" else "显示摇杆", act(JOY, 3)) }
            .build()
    }
}
