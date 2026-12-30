package com.zlc.shenxing

import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class Place(val id: Long, val name: String, val lat: Double, val lng: Double, val group: String = "", val at: Long = System.currentTimeMillis()) {
    val p get() = LL(lat, lng)
}

data class Route(val id: Long, val name: String, val pts: List<LL>, val loop: Loop, val at: Long = System.currentTimeMillis())

data class Prefs(
    val gait: Int = 0,
    val speeds: List<Double> = DEFAULT_SPEEDS,
    val altitude: Double = 20.0,
    val accuracy: Double = 5.0,
    val drift: Double = 0.0,
    val wave: Boolean = true,
    val autoJoy: Boolean = true,
    val joySize: Int = 1,
    val joyAlpha: Double = 0.95,
    val haptic: Boolean = true,
    val keepDays: Int = 30,
    val satellite: Boolean = false,
    val amapKey: String = "",
    val copyDatum: Datum = Datum.GCJ,
    val agreed: Boolean = false,
    /** Packages that get the real position whenever they are open. */
    val realApps: Set<String> = emptySet(),
) {
    val speed get() = speeds[gait.coerceIn(0, speeds.lastIndex)]

    companion object {
        val DEFAULT_SPEEDS = listOf(1.3, 3.0, 5.0, 14.0)
        val GAITS = listOf("步行", "跑步", "骑行", "驾车")
    }
}

object Store {
    private lateinit var file: AtomicFile
    private lateinit var sp: SharedPreferences
    private val io = Executors.newSingleThreadExecutor()

    private val _prefs = MutableStateFlow(Prefs())
    private val _favs = MutableStateFlow<List<Place>>(emptyList())
    private val _recent = MutableStateFlow<List<Place>>(emptyList())
    private val _routes = MutableStateFlow<List<Route>>(emptyList())
    val prefs: StateFlow<Prefs> = _prefs
    val favs: StateFlow<List<Place>> = _favs
    val recent: StateFlow<List<Place>> = _recent
    val routes: StateFlow<List<Route>> = _routes

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("state", Context.MODE_PRIVATE)
        file = AtomicFile(File(ctx.filesDir, "data.json"))
        runCatching { load(JSONObject(String(file.readFully()))) }
        prune()
    }

    // ---- last camera and last simulated point: small and frequent, kept out of the main file
    var lastPoint: LL?
        get() = if (sp.contains("lat")) LL(Double.fromBits(sp.getLong("lat", 0)), Double.fromBits(sp.getLong("lng", 0))) else null
        set(v) { if (v != null) sp.edit().putLong("lat", v.lat.toRawBits()).putLong("lng", v.lng.toRawBits()).apply() }
    var lastName: String
        get() = sp.getString("name", "") ?: ""
        set(v) { sp.edit().putString("name", v).apply() }
    var running: Boolean
        get() = sp.getBoolean("run", false)
        set(v) { sp.edit().putBoolean("run", v).apply() }
    var boot: Int
        get() = sp.getInt("boot", -1)
        set(v) { sp.edit().putInt("boot", v).apply() }
    var camera: Triple<Double, Double, Double>?
        get() = if (sp.contains("cz")) Triple(sp.getFloat("ca", 0f).toDouble(), sp.getFloat("co", 0f).toDouble(), sp.getFloat("cz", 0f).toDouble()) else null
        set(v) { if (v != null) sp.edit().putFloat("ca", v.first.toFloat()).putFloat("co", v.second.toFloat()).putFloat("cz", v.third.toFloat()).apply() }
    var joyX: Int
        get() = sp.getInt("jx", -1)
        set(v) { sp.edit().putInt("jx", v).apply() }
    var joyY: Int
        get() = sp.getInt("jy", -1)
        set(v) { sp.edit().putInt("jy", v).apply() }

    fun set(f: (Prefs) -> Prefs) { _prefs.update(f); Engine.applyPrefs(); save() }

    fun addFav(p: LL, name: String, group: String = "") {
        _favs.update { l -> listOf(Place(System.nanoTime(), name, p.lat, p.lng, group)) + l.filterNot { Geo.dist(it.p, p) < 1 } }
        save()
    }
    fun favAt(p: LL, list: List<Place> = _favs.value) = list.firstOrNull { Geo.dist(it.p, p) < 5 }
    fun editFav(id: Long, name: String, group: String) { _favs.update { l -> l.map { if (it.id == id) it.copy(name = name, group = group) else it } }; save() }
    fun delFav(id: Long) { _favs.update { l -> l.filterNot { it.id == id } }; save() }

    fun visit(p: LL, name: String) {
        _recent.update { l -> (listOf(Place(System.nanoTime(), name, p.lat, p.lng)) + l.filterNot { Geo.dist(it.p, p) < 5 }).take(200) }
        prune(); save()
    }
    fun nameRecent(p: LL, name: String) {
        _recent.update { l -> l.map { if (Geo.dist(it.p, p) < 1) it.copy(name = name) else it } }; save()
    }
    fun delRecent(id: Long) { _recent.update { l -> l.filterNot { it.id == id } }; save() }
    fun clearRecent() { _recent.value = emptyList(); save() }

    fun addRoute(name: String, pts: List<LL>, loop: Loop) { _routes.update { listOf(Route(System.nanoTime(), name, pts, loop)) + it }; save() }
    fun renameRoute(id: Long, name: String) { _routes.update { l -> l.map { if (it.id == id) it.copy(name = name) else it } }; save() }
    fun delRoute(id: Long) { _routes.update { l -> l.filterNot { it.id == id } }; save() }

    private fun prune() {
        val d = _prefs.value.keepDays
        if (d > 0) { val min = System.currentTimeMillis() - d * 86_400_000L; _recent.update { l -> l.filter { it.at >= min } } }
    }

    private fun save() {
        val snap = export().toString()
        io.execute {
            val o = runCatching { file.startWrite() }.getOrNull() ?: return@execute
            try { o.write(snap.toByteArray()); file.finishWrite(o) } catch (e: Exception) { file.failWrite(o) }
        }
    }

    fun export(): JSONObject {
        fun places(l: List<Place>) = JSONArray().apply { l.forEach { put(JSONObject().put("id", it.id).put("n", it.name).put("a", it.lat).put("o", it.lng).put("g", it.group).put("t", it.at)) } }
        val p = _prefs.value
        return JSONObject().put("app", "shenxing").put("v", 1)
            .put("favs", places(_favs.value)).put("recent", places(_recent.value))
            .put("routes", JSONArray().apply {
                _routes.value.forEach { r ->
                    put(JSONObject().put("id", r.id).put("n", r.name).put("l", r.loop.name).put("t", r.at)
                        .put("p", JSONArray().apply { r.pts.forEach { put(it.lat); put(it.lng) } }))
                }
            })
            .put("prefs", JSONObject().put("gait", p.gait).put("speeds", JSONArray(p.speeds)).put("alt", p.altitude).put("acc", p.accuracy)
                .put("drift", p.drift).put("wave", p.wave).put("autoJoy", p.autoJoy).put("joySize", p.joySize).put("joyAlpha", p.joyAlpha)
                .put("haptic", p.haptic).put("keep", p.keepDays).put("sat", p.satellite).put("key", p.amapKey).put("copy", p.copyDatum.name).put("ok", p.agreed).put("real", JSONArray(p.realApps)))
    }

    private fun places(a: JSONArray?): List<Place> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        val o = a!!.getJSONObject(i)
        val la = o.optDouble("a"); val lo = o.optDouble("o")
        if (la.isNaN() || lo.isNaN() || la !in -90.0..90.0 || lo !in -180.0..180.0) null
        else Place(o.optLong("id", System.nanoTime() + i), o.optString("n"), la, lo, o.optString("g"), o.optLong("t"))
    }

    private fun routes(a: JSONArray?): List<Route> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        val o = a!!.getJSONObject(i); val c = o.optJSONArray("p") ?: return@mapNotNull null
        val pts = (0 until c.length() / 2).map { LL(c.getDouble(2 * it), c.getDouble(2 * it + 1)) }
        if (pts.size < 2) null else Route(o.optLong("id", System.nanoTime() + i), o.optString("n"), pts, runCatching { Loop.valueOf(o.optString("l")) }.getOrDefault(Loop.ONCE), o.optLong("t"))
    }

    private fun load(j: JSONObject) {
        _favs.value = places(j.optJSONArray("favs"))
        _recent.value = places(j.optJSONArray("recent"))
        _routes.value = routes(j.optJSONArray("routes"))
        j.optJSONObject("prefs")?.let { o ->
            val d = Prefs()
            val s = o.optJSONArray("speeds")
            _prefs.value = Prefs(
                gait = o.optInt("gait").coerceIn(0, 3),
                speeds = if (s != null && s.length() == 4) (0..3).map { s.getDouble(it).coerceIn(0.1, 100.0) } else d.speeds,
                altitude = o.optDouble("alt", d.altitude), accuracy = o.optDouble("acc", d.accuracy), drift = o.optDouble("drift", d.drift),
                wave = o.optBoolean("wave", d.wave), autoJoy = o.optBoolean("autoJoy", d.autoJoy), joySize = o.optInt("joySize", d.joySize).coerceIn(0, 2),
                joyAlpha = o.optDouble("joyAlpha", d.joyAlpha), haptic = o.optBoolean("haptic", d.haptic), keepDays = o.optInt("keep", d.keepDays),
                satellite = o.optBoolean("sat", d.satellite), amapKey = o.optString("key"),
                copyDatum = runCatching { Datum.valueOf(o.optString("copy")) }.getOrDefault(d.copyDatum), agreed = o.optBoolean("ok"),
                realApps = o.optJSONArray("real")?.let { r -> (0 until r.length()).map { r.optString(it) }.filter { it.isNotBlank() }.toSet() } ?: emptySet(),
            )
        }
    }

    /** Merges a backup into what is here. Returns how many new places and routes came in, or null if it isn't a backup. */
    fun import(text: String): Pair<Int, Int>? {
        val j = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (j.optString("app") != "shenxing") return null
        return runCatching {
            val f = places(j.optJSONArray("favs")).filter { favAt(it.p) == null }
            val have = _routes.value.map { it.pts }.toSet()
            val r = routes(j.optJSONArray("routes")).filter { it.pts !in have }
            _favs.update { it + f }; _routes.update { it + r }
            save()
            f.size to r.size
        }.getOrNull()
    }
}
