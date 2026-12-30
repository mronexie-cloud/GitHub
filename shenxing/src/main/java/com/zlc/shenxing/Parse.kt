package com.zlc.shenxing

import java.net.URLDecoder
import java.util.Locale
import kotlin.math.abs

/** Reads coordinates out of whatever people paste: plain numbers, degrees, map links, GPX/KML. */
object Parse {
    class Hit(val p: LL, val datum: Datum?, val name: String? = null)

    private const val N = """[-+]?\d{1,3}(?:\.\d+)?"""
    private val DMS = Regex("""(\d{1,3})\s*[°度]\s*(\d{1,2}(?:\.\d+)?)\s*['′分]\s*(?:(\d{1,2}(?:\.\d+)?)\s*(?:["″秒]|''))?\s*([NSEWnsew北南东西])?""")
    private val URL = Regex("""https?://[^\s，。、"'<>）)】]+""")

    fun url(text: String): String? = URL.find(text)?.value

    private fun ok(la: Double, lo: Double) = abs(la) <= 90 && abs(lo) <= 180 && (la != 0.0 || lo != 0.0)

    private fun order(a: Double, b: Double): LL? = when {
        abs(a) > 90 && ok(b, a) -> LL(b, a)
        // two small numbers inside China's box written "lng,lat" always have lng > 73, covered above except 73..90
        a in 73.0..90.0 && b in 17.0..54.0 && Coord.shifted(LL(b, a)) && !Coord.shifted(LL(a, b)) -> LL(b, a)
        ok(a, b) -> LL(a, b)
        else -> null
    }

    /** Plain typed coordinates. The whole text has to be coordinates, so "3 5路" is still a search. */
    fun plain(text: String): LL? {
        val t = text.trim()
        val d = DMS.findAll(t).toList()
        if (d.size == 2) {
            fun v(m: MatchResult): Double {
                val x = m.groupValues[1].toDouble() + m.groupValues[2].toDouble() / 60 + (m.groupValues[3].toDoubleOrNull() ?: 0.0) / 3600
                return if (m.groupValues[4].uppercase() in listOf("S", "W", "南", "西")) -x else x
            }
            val isLng = d[0].groupValues[4].uppercase() in listOf("E", "W", "东", "西")
            val a = v(d[0]); val b = v(d[1])
            return if (isLng) LL(b, a).takeIf { ok(b, a) } else order(a, b)
        }
        val clean = t.replace(Regex("(?i)纬度|经度|坐标|latitude|longitude|lat|lng|lon|[:：=()（）\\[\\]°]"), " ").trim()
        val m = Regex("""^($N)\s*[,，;；/\s]\s*($N)$""").find(clean) ?: return null
        val a = m.groupValues[1]; val b = m.groupValues[2]
        if (!a.contains('.') && !b.contains('.')) return null
        val lngFirst = Regex("(?i)^\\W*(经度|lng|lon|longitude)").containsMatchIn(t)
        val x = a.toDouble(); val y = b.toDouble()
        return if (lngFirst) LL(y, x).takeIf { ok(y, x) } else order(x, y)
    }

    /** A map link (already expanded if it was a short one). */
    fun link(raw: String): Hit? {
        val u = runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)
        fun q(k: String) = Regex("""[?&#;]$k=([^&#]*)""").find(u)?.groupValues?.get(1)
        fun pair(s: String?): Pair<Double, Double>? {
            val m = Regex("""^\s*($N)\s*,\s*($N)""").find(s ?: return null) ?: return null
            return m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
        }
        val host = Regex("""^[a-z]+://([^/?#]+)""", RegexOption.IGNORE_CASE).find(u)?.groupValues?.get(1)?.lowercase() ?: ""
        if (u.startsWith("geo:", true)) {
            val head = pair(u.substring(4))
            val qs = q("q")
            val p = pair(qs) ?: head
            val label = Regex("""\(([^)]+)\)""").find(qs ?: "")?.groupValues?.get(1)
            return p?.takeIf { ok(it.first, it.second) }?.let { Hit(LL(it.first, it.second), Datum.WGS, label) }
        }
        if ("amap.com" in host || "gaode.com" in host || "autonavi.com" in host) {
            // p=POIID,lat,lng,name,address
            q("p")?.split(',')?.let { a ->
                if (a.size >= 3) {
                    val la = a[1].toDoubleOrNull(); val lo = a[2].toDoubleOrNull()
                    if (la != null && lo != null && ok(la, lo)) return Hit(LL(la, lo), Datum.GCJ, a.getOrNull(3)?.ifBlank { null })
                }
            }
            q("q")?.split(',')?.let { a ->
                val la = a.getOrNull(0)?.toDoubleOrNull(); val lo = a.getOrNull(1)?.toDoubleOrNull()
                if (la != null && lo != null && ok(la, lo)) return Hit(LL(la, lo), Datum.GCJ, a.getOrNull(2)?.ifBlank { null })
            }
            for (k in listOf("position", "to", "dest", "center", "lnglat", "location")) pair(q(k))?.let { (a, b) ->
                order(a, b)?.let { return Hit(it, Datum.GCJ, q("name") ?: q(k)?.split(',')?.getOrNull(2)) }
            }
            val la = q("lat")?.toDoubleOrNull() ?: q("dlat")?.toDoubleOrNull()
            val lo = q("lon")?.toDoubleOrNull() ?: q("lng")?.toDoubleOrNull() ?: q("dlon")?.toDoubleOrNull()
            if (la != null && lo != null && ok(la, lo)) return Hit(LL(la, lo), Datum.GCJ, q("name") ?: q("dname"))
        }
        if ("baidu.com" in host) {
            for (k in listOf("location", "latlng", "destination")) {
                val s = q(k)?.removePrefix("latlng:")
                pair(s)?.let { (a, b) ->
                    val d = when (q("coord_type")) { "wgs84" -> Datum.WGS; "gcj02" -> Datum.GCJ; else -> Datum.BD }
                    order(a, b)?.let { return Hit(it, d, q("title") ?: q("name")) }
                }
            }
        }
        if ("qq.com" in host) {
            for (k in listOf("marker", "coord", "center", "pointx")) {
                val s = q(k)?.removePrefix("coord:")
                pair(s)?.let { (a, b) -> order(a, b)?.let { return Hit(it, Datum.GCJ, Regex("title:([^;]+)").find(u)?.groupValues?.get(1)) } }
            }
        }
        if ("google." in host || "goo.gl" in host || "apple.com" in host || "openstreetmap" in host) {
            // Google and Apple draw mainland China on shifted tiles, OSM never does
            val d = if ("openstreetmap" in host) Datum.WGS else Datum.GCJ
            val name = Regex("""/place/([^/@]+)""").find(u)?.groupValues?.get(1)?.replace('+', ' ')?.takeIf { plain(it) == null }
            Regex("""!3d($N)!4d($N)""").find(u)?.let { return Hit(LL(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()), d, name) }
            for (k in listOf("q", "query", "ll", "daddr", "destination", "coordinate", "center")) pair(q(k))?.let { (a, b) -> if (ok(a, b)) return Hit(LL(a, b), d, name) }
            val mla = q("mlat")?.toDoubleOrNull(); val mlo = q("mlon")?.toDoubleOrNull()
            if (mla != null && mlo != null) return Hit(LL(mla, mlo), d)
            Regex("""[@/=]($N),($N)(?:,|/|$)""").find(u)?.let { val a = it.groupValues[1].toDouble(); val b = it.groupValues[2].toDouble(); if (ok(a, b)) return Hit(LL(a, b), d, name) }
            Regex("""map=\d+/($N)/($N)""").find(u)?.let { return Hit(LL(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()), d) }
        }
        return null
    }

    /** GPX (trk, rte or wpt) and KML lines, always WGS-84. */
    fun trackFile(text: String): List<LL> {
        for (tag in listOf("trkpt", "rtept", "wpt")) {
            val r = Regex("<$tag\\b([^>]*)>").findAll(text).mapNotNull { m ->
                val la = Regex("""\blat\s*=\s*["']([^"']+)["']""").find(m.groupValues[1])?.groupValues?.get(1)?.toDoubleOrNull()
                val lo = Regex("""\blon\s*=\s*["']([^"']+)["']""").find(m.groupValues[1])?.groupValues?.get(1)?.toDoubleOrNull()
                if (la != null && lo != null && ok(la, lo)) LL(la, lo) else null
            }.toList()
            if (r.size >= 2) return r
        }
        val best = Regex("<coordinates>([^<]*)</coordinates>").findAll(text).map { m ->
            m.groupValues[1].trim().split(Regex("\\s+")).mapNotNull { c ->
                val a = c.split(','); val lo = a.getOrNull(0)?.toDoubleOrNull(); val la = a.getOrNull(1)?.toDoubleOrNull()
                if (la != null && lo != null && ok(la, lo)) LL(la, lo) else null
            }
        }.maxByOrNull { it.size } ?: emptyList()
        return if (best.size >= 2) best else emptyList()
    }

    fun gpx(name: String, pts: List<LL>): String = buildString {
        val n = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Shenxing\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n<trk><name>$n</name><trkseg>\n")
        pts.forEach { append(String.format(Locale.US, "<trkpt lat=\"%.7f\" lon=\"%.7f\"/>\n", it.lat, it.lng)) }
        append("</trkseg></trk>\n</gpx>\n")
    }
}

object Fmt {
    fun ll(p: LL, digits: Int = 6): String = String.format(Locale.US, "%.${digits}f, %.${digits}f", p.lat, p.lng)
    fun dist(m: Double): String = if (m < 1000) "${m.toInt()} 米" else String.format(Locale.US, if (m < 100_000) "%.2f 公里" else "%.0f 公里", m / 1000)
    fun kmh(ms: Double): String = String.format(Locale.US, "%.1f", ms * 3.6)
    fun time(s: Double): String {
        val t = s.toLong()
        return when { t < 60 -> "$t 秒"; t < 3600 -> "${t / 60} 分 ${t % 60} 秒"; else -> "${t / 3600} 小时 ${t % 3600 / 60} 分" }
    }
}
