package com.zlc.shenxing

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Loop(val label: String) { ONCE("单次"), BACK("往返"), RING("绕圈") }
enum class Mode { HOLD, JOY, ROUTE }

/** A polyline that can be asked "where are you after d metres". */
class Track(raw: List<LL>, val loop: Loop) {
    val pts: List<LL>
    private val cum: DoubleArray
    /** One pass along the line, in metres. */
    val length: Double

    init {
        val p = raw.filterIndexed { i, q -> i == 0 || Geo.dist(raw[i - 1], q) > 0.05 }
        pts = if (loop == Loop.RING && p.size > 2 && Geo.dist(p.first(), p.last()) > 0.05) p + p.first() else p
        cum = DoubleArray(pts.size)
        for (i in 1 until pts.size) cum[i] = cum[i - 1] + Geo.dist(pts[i - 1], pts[i])
        length = cum.lastOrNull() ?: 0.0
    }

    class At(val p: LL, val bearing: Double)

    fun ended(d: Double) = loop == Loop.ONCE && d >= length

    fun at(d: Double): At {
        if (pts.size < 2 || length <= 0) return At(pts.first(), 0.0)
        var x = d; var back = false
        when (loop) {
            Loop.ONCE -> x = d.coerceIn(0.0, length)
            Loop.RING -> x = d.mod(length)
            Loop.BACK -> { x = d.mod(2 * length); if (x > length) { x = 2 * length - x; back = true } }
        }
        var i = cum.binarySearch(x)
        if (i < 0) i = -i - 2
        i = i.coerceIn(0, pts.size - 2)
        val a = pts[i]; val b = pts[i + 1]
        val f = ((x - cum[i]) / (cum[i + 1] - cum[i])).coerceIn(0.0, 1.0)
        val br = Geo.bearing(a, b)
        return At(LL(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f), if (back) (br + 180) % 360 else br)
    }
}

/** The moving point. Pure logic, no Android: call [step] with the elapsed seconds. */
class Sim(private val rnd: Random = Random.Default) {
    var pos = LL(0.0, 0.0); private set
    var bearing = 0.0; private set
    var speed = 0.0; private set
    var mode = Mode.HOLD; private set
    var track: Track? = null; private set
    var done = 0.0; private set
    var paused = false
    var finished = false; private set

    /** Cruising speed in m/s for joystick at full tilt and for routes. */
    var cruise = 1.3
    var wave = true
    var driftRadius = 0.0

    private var joyPower = 0.0
    private var wavePhase = 0.0
    private var dx = 0.0
    private var dy = 0.0

    fun place(p: LL) { pos = p; track = null; mode = Mode.HOLD; speed = 0.0; joyPower = 0.0; finished = false; paused = false }

    fun joy(deg: Double, power: Double) {
        joyPower = power.coerceIn(0.0, 1.0)
        if (joyPower > 0) {
            bearing = deg
            if (track != null && mode == Mode.ROUTE) paused = true
            mode = Mode.JOY
        } else if (mode == Mode.JOY) mode = if (track != null) Mode.ROUTE else Mode.HOLD
    }

    fun follow(t: Track) {
        track = t; done = 0.0; paused = false; finished = false; joyPower = 0.0; mode = Mode.ROUTE
        val a = t.at(0.0); pos = a.p; bearing = a.bearing
    }

    fun endRoute() { track = null; paused = false; finished = false; if (mode == Mode.ROUTE) mode = Mode.HOLD; speed = 0.0 }

    fun step(dt: Double) {
        wavePhase += dt
        val k = if (wave) 1 + 0.06 * sin(wavePhase * 0.9) + 0.04 * sin(wavePhase * 0.37 + 1) else 1.0
        when {
            mode == Mode.JOY && joyPower > 0 -> {
                speed = cruise * joyPower * k
                pos = Geo.move(pos, bearing, speed * dt)
            }
            mode == Mode.ROUTE && !paused && !finished -> {
                val t = track ?: return
                speed = cruise * k
                done += speed * dt
                val a = t.at(done)
                pos = a.p; bearing = a.bearing
                if (t.ended(done)) { done = t.length; finished = true; speed = 0.0 }
            }
            else -> speed = 0.0
        }
        if (driftRadius > 0) {
            // slow random wander that is always pulled back towards the true point
            val s = driftRadius * 0.35 * min(1.0, kotlin.math.sqrt(dt))
            dx += -dx * 0.12 * dt + (rnd.nextDouble() - .5) * s
            dy += -dy * 0.12 * dt + (rnd.nextDouble() - .5) * s
            val h = hypot(dx, dy)
            if (h > driftRadius) { dx *= driftRadius / h; dy *= driftRadius / h }
        } else { dx = 0.0; dy = 0.0 }
    }

    /** What gets reported to the system. */
    fun reported(): LL {
        if (abs(dx) + abs(dy) < 1e-9) return pos
        val mLat = 111_320.0
        return LL(pos.lat + dy / mLat, pos.lng + dx / (mLat * cos(Math.toRadians(pos.lat)).coerceAtLeast(0.01)))
    }
}
