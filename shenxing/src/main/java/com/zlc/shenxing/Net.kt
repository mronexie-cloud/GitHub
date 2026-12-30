package com.zlc.shenxing

import android.content.Context
import android.location.Address
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class Found(val name: String, val detail: String, val p: LL, val rough: Boolean = false)

object Net {
    private const val UA = "ShenxingLocation/${BuildConfig.VERSION_NAME} (Android; com.zlc.shenxing)"
    private const val OSM = "https://nominatim.openstreetmap.org"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun open(u: String, follow: Boolean = true) = (URL(u).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000; readTimeout = 12000; instanceFollowRedirects = follow
        setRequestProperty("User-Agent", UA); setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.5")
    }

    private fun get(u: String): String {
        val c = open(u)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /** Searches by name. Throws IOException only when every source failed to answer. */
    suspend fun search(c: Context, q: String, near: LL?): List<Found> = withContext(Dispatchers.IO) {
        coroutineScope {
            val key = Store.prefs.value.amapKey
            val amap = async { if (key.isBlank()) null else runCatching { amapPoi(get("https://restapi.amap.com/v3/place/text?keywords=${enc(q)}&offset=20&page=1&key=${enc(key)}")) }.getOrNull() }
            val osm = async { runCatching { nominatim(get("$OSM/search?q=${enc(q)}&format=jsonv2&limit=12&accept-language=zh-CN" + bias(near))) } }
            val sys = async { system(c, q) }
            val a = amap.await().orEmpty(); val o = osm.await()
            var all = a + o.getOrDefault(emptyList())
            if (all.isEmpty()) all = sys.await() else sys.cancel()
            if (all.isEmpty() && o.isFailure) throw IOException("offline")
            val out = ArrayList<Found>()
            for (f in all) if (out.none { it.name == f.name && Geo.dist(it.p, f.p) < 200 }) out += f
            out
        }
    }

    private fun bias(p: LL?): String {
        p ?: return ""
        fun f(d: Double) = String.format(Locale.US, "%.4f", d)
        return "&viewbox=${f(p.lng - 0.6)},${f(p.lat + 0.6)},${f(p.lng + 0.6)},${f(p.lat - 0.6)}"
    }

    fun nominatim(json: String): List<Found> {
        val a = JSONArray(json)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val full = o.optString("display_name")
            val name = o.optString("name").ifBlank { full.substringBefore(',') }
            Found(name, chineseOrder(full, name), LL(o.getDouble("lat"), o.getDouble("lon")))
        }
    }

    /** OSM lists small to large and mixes in postcodes; Chinese readers expect large to small. */
    fun chineseOrder(full: String, skip: String): String =
        full.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != skip && !it.matches(Regex("\\d{4,7}")) }
            .reversed().let { if (it.size > 1 && it[0] == "中国") it.drop(1) else it }.take(6).joinToString(" ")

    fun amapPoi(json: String): List<Found> {
        val o = JSONObject(json)
        if (o.optString("status") != "1") return emptyList()
        val a = o.optJSONArray("pois") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val x = a.getJSONObject(i)
            val l = x.optString("location").split(',')
            val lo = l.getOrNull(0)?.toDoubleOrNull() ?: return@mapNotNull null
            val la = l.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
            fun s(k: String) = (x.opt(k) as? String).orEmpty() // empty fields come back as []
            Found(s("name"), listOf(s("cityname"), s("adname"), s("address")).filter { it.isNotBlank() }.distinct().joinToString(" "), Coord.fromGcj(LL(la, lo)))
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun system(c: Context, q: String): List<Found> = withTimeoutOrNull(9000) {
        runCatching {
            if (!Geocoder.isPresent()) return@runCatching emptyList()
            (Geocoder(c, Locale.CHINA).getFromLocationName(q, 8) ?: emptyList<Address>()).map {
                Found(it.featureName?.takeIf { n -> n.length > 1 } ?: q, it.getAddressLine(0) ?: listOfNotNull(it.adminArea, it.locality, it.thoroughfare).joinToString(" "), LL(it.latitude, it.longitude), rough = true)
            }
        }.getOrDefault(emptyList())
    } ?: emptyList()

    /** A short readable name for a point, or null. */
    suspend fun nameOf(p: LL): String? = withContext(Dispatchers.IO) {
        runCatching { reverseName(get(String.format(Locale.US, "$OSM/reverse?lat=%.6f&lon=%.6f&format=jsonv2&zoom=18&accept-language=zh-CN", p.lat, p.lng))) }.getOrNull()
    }

    fun reverseName(json: String): String? {
        val o = JSONObject(json)
        val a = o.optJSONObject("address") ?: return null
        fun g(vararg k: String) = k.firstNotNullOfOrNull { a.optString(it).ifBlank { null } }
        val area = g("city_district", "district", "suburb", "town", "county", "city", "state")
        val spot = o.optString("name").ifBlank { null } ?: g("road", "neighbourhood", "quarter", "village", "suburb")
        return listOfNotNull(area.takeIf { it != spot }, spot).joinToString(" · ").ifBlank { null }
    }

    /** Snaps way points to real roads. */
    suspend fun roads(pts: List<LL>, gait: Int): List<LL> = withContext(Dispatchers.IO) {
        val prof = when (gait) { 2 -> "bike"; 3 -> "car"; else -> "foot" }
        val c = pts.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat) }
        osrm(get("https://routing.openstreetmap.de/routed-$prof/route/v1/driving/$c?overview=full&geometries=geojson&continue_straight=false"))
    }

    fun osrm(json: String): List<LL> {
        val o = JSONObject(json)
        if (o.optString("code") != "Ok") throw IOException(o.optString("message"))
        val a = o.getJSONArray("routes").getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
        return (0 until a.length()).map { a.getJSONArray(it).let { c -> LL(c.getDouble(1), c.getDouble(0)) } }
    }

    /** Opens the link the user shared and follows it until a coordinate shows up. */
    suspend fun expand(link: String): Parse.Hit? = withContext(Dispatchers.IO) {
        var u = link
        repeat(6) {
            Parse.link(u)?.let { return@withContext it }
            if (!u.startsWith("http")) return@withContext null
            val c = open(u, follow = false)
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    val next = c.getHeaderField("Location") ?: return@withContext null
                    u = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(next)) next else URL(URL(u), next).toString()
                } else if (code == 200) {
                    val body = c.inputStream.bufferedReader().use { r -> val b = CharArray(300_000); var n = 0; while (n < b.size) { val k = r.read(b, n, b.size - n); if (k < 0) break; n += k }; String(b, 0, n) }
                    return@withContext Regex("""(?:https?|geo|androidamap|iosamap|baidumap)[^\s"'<>\\]{10,600}""").findAll(body).take(400).firstNotNullOfOrNull { m -> Parse.link(m.value.replace("&amp;", "&")) }
                } else return@withContext null
            } finally { c.disconnect() }
        }
        Parse.link(u)
    }
}
