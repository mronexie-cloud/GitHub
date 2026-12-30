package com.zlc.shenxing

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class LogicTest {
    private fun near(a: LL, b: LL, m: Double) = assertTrue("$a vs $b = ${Geo.dist(a, b)} m", Geo.dist(a, b) <= m)

    @Test fun datum() {
        // Tiananmen: published WGS/GCJ/BD values
        val w = LL(39.907333, 116.391083)
        near(Coord.toGcj(w), LL(39.908736, 116.397325), 5.0)
        near(Coord.toBd(w), LL(39.915038, 116.403697), 8.0)
        val r = Random(1)
        repeat(3000) {
            val p = LL(r.nextDouble(18.0, 53.0), r.nextDouble(74.0, 134.0))
            if (Coord.shifted(p) && Coord.shifted(Coord.toGcj(p))) { near(Coord.fromGcj(Coord.toGcj(p)), p, 0.05); near(Coord.fromBd(Coord.toBd(p)), p, 1.0) }
        }
        for (p in listOf(LL(3.158, 101.712), LL(1.35, 103.8), LL(25.04, 121.51), LL(13.75, 100.5), LL(35.68, 139.76))) assertEquals(p, Coord.toGcj(p))
        for (p in listOf(LL(22.28, 114.19), LL(22.2, 113.54), LL(22.54, 114.06), LL(43.8, 87.6))) assertTrue(Coord.shifted(p))
    }

    @Test fun walking() {
        val a = LL(39.9, 116.4)
        val b = Geo.move(a, 90.0, 100.0); val c = Geo.move(b, 0.0, 100.0)
        assertEquals(100.0, Geo.dist(a, b), 0.01); assertEquals(90.0, Geo.bearing(a, b), 0.01)
        val s = Sim(Random(2)); s.wave = false; s.cruise = 2.0
        s.place(a); s.follow(Track(listOf(a, b, c), Loop.ONCE))
        repeat(500) { s.step(0.2) } // 100 s * 2 m/s = 200 m
        near(s.pos, c, 0.5); s.step(0.2); assertTrue(s.finished); assertEquals(0.0, s.speed, 0.0)
        s.follow(Track(listOf(a, b, c), Loop.BACK)); repeat(1000) { s.step(0.2) }; near(s.pos, a, 0.5); assertFalse(s.finished)
        repeat(250) { s.step(0.2) }; near(s.pos, b, 0.5)
        s.follow(Track(listOf(a, b, c), Loop.RING)); assertEquals(341.42, s.track!!.length, 0.1)
        repeat(100) { s.step(341.42 / 2 / 100) }; near(s.pos, a, 0.5)
    }

    @Test fun joystick() {
        val a = LL(39.9, 116.4); val s = Sim(Random(3)); s.wave = false; s.cruise = 3.0; s.place(a)
        s.joy(45.0, 0.5); repeat(50) { s.step(0.2) }
        assertEquals(15.0, Geo.dist(a, s.pos), 0.05); assertEquals(45.0, Geo.bearing(a, s.pos), 0.1)
        s.joy(0.0, 0.0); val p = s.pos; s.step(1.0); assertEquals(p, s.pos); assertEquals(0.0, s.speed, 0.0)
        // pushing the stick during a route pauses it; resuming goes on along the line
        s.follow(Track(listOf(a, Geo.move(a, 0.0, 500.0)), Loop.ONCE)); s.step(10.0); s.joy(90.0, 1.0); s.step(1.0); s.joy(0.0, 0.0)
        assertTrue(s.paused); s.step(5.0); assertEquals(30.0, s.done, 0.01); s.paused = false; s.step(1.0); assertEquals(33.0, s.done, 0.01)
    }

    @Test fun drift() {
        val a = LL(39.9, 116.4); val s = Sim(Random(4)); s.driftRadius = 5.0; s.place(a)
        var max = 0.0; var far = 0
        repeat(20000) { s.step(0.2); val d = Geo.dist(a, s.reported()); max = maxOf(max, d); if (d > .5) far++ }
        assertTrue("$max", max <= 5.05 && max > 1); assertTrue(far > 5000); assertEquals(a, s.pos)
    }

    @Test fun parsing() {
        val p = LL(39.9, 116.4)
        for (t in listOf("39.9,116.4", "116.4, 39.9", "39.9 116.4", "纬度：39.9 经度：116.4", "经度116.4，纬度39.9", "(39.9，116.4)", "lat: 39.9, lng: 116.4", "39°54'0\"N 116°24'0\"E", "东经116°24′ 北纬39°54′".replace("东经","").replace("北纬",""))) assertEquals(t, p.toString(), Parse.plain(t)?.let { LL(Math.round(it.lat * 1e6) / 1e6, Math.round(it.lng * 1e6) / 1e6) }.toString())
        assertEquals(LL(3.158, 101.712), Parse.plain("3.158, 101.712")); assertEquals(LL(43.8, 87.6), Parse.plain("87.6,43.8")); assertEquals(LL(-33.86, 151.2), Parse.plain("-33.86,151.2"))
        for (t in listOf("人民路 35 号", "3 5", "2024.12.29", "深圳北站", "138.5", "39.9,116.4,5", "")) assertNull(t, Parse.plain(t))
        fun link(u: String, d: Datum, la: Double, lo: Double, n: String? = null) { val h = Parse.link(u); assertNotNull(u, h); assertEquals(d, h!!.datum); assertEquals(la, h.p.lat, 1e-6); assertEquals(lo, h.p.lng, 1e-6); if (n != null) assertEquals(n, h.name) }
        link("https://wb.amap.com/?p=B000A83M61%2C39.908722%2C116.397496%2C%E5%A4%A9%E5%AE%89%E9%97%A8%2C%E9%95%BF%E5%AE%89%E8%A1%97&src=app", Datum.GCJ, 39.908722, 116.397496, "天安门")
        link("https://wb.amap.com/?q=39.908722,116.397496,%E5%A4%A9%E5%AE%89%E9%97%A8", Datum.GCJ, 39.908722, 116.397496, "天安门")
        link("https://uri.amap.com/marker?position=116.473195,39.993253&name=x", Datum.GCJ, 39.993253, 116.473195, "x")
        link("https://api.map.baidu.com/marker?location=40.047669,116.313082&title=t&output=html", Datum.BD, 40.047669, 116.313082, "t")
        link("https://apis.map.qq.com/uri/v1/marker?marker=coord:39.892326,116.342763;title:abc;addr:d", Datum.GCJ, 39.892326, 116.342763, "abc")
        link("https://www.google.com/maps/place/KLCC/@3.15,101.70,17z/data=!3m1!4b1!4m5!3d3.157764!4d101.711861", Datum.GCJ, 3.157764, 101.711861, "KLCC")
        link("https://www.google.com/maps/@3.15,101.70,17z", Datum.GCJ, 3.15, 101.70)
        link("https://maps.google.com/?q=3.15,101.7", Datum.GCJ, 3.15, 101.7)
        link("https://www.openstreetmap.org/#map=17/3.15/101.7", Datum.WGS, 3.15, 101.7)
        link("geo:0,0?q=3.15,101.7(KL)", Datum.WGS, 3.15, 101.7, "KL"); link("geo:3.15,101.7?z=10", Datum.WGS, 3.15, 101.7)
        assertNull(Parse.link("https://example.com/?q=3.1,101.7"))
        assertEquals("https://surl.amap.com/abc", Parse.url("【天安门】长安街 https://surl.amap.com/abc"))
    }

    @Test fun files() {
        val l = listOf(LL(1.5, 103.5), LL(1.6, 103.6), LL(-1.7, 103.7))
        assertEquals(l, Parse.trackFile(Parse.gpx("a<b&c", l)))
        assertEquals(l.take(2), Parse.trackFile("<gpx><rte><rtept lon='103.5' lat='1.5'><name>x</name></rtept><rtept lat=\"1.6\" lon=\"103.6\"/></rte></gpx>"))
        assertEquals(l, Parse.trackFile("<kml><LineString><coordinates>\n103.5,1.5,0 103.6,1.6,0\n103.7,-1.7,0 </coordinates></LineString></kml>"))
        assertTrue(Parse.trackFile("hello").isEmpty())
    }

    @Test fun answers() {
        val a = Net.amapPoi("""{"status":"1","pois":[{"name":"深圳北站","location":"114.029211,22.609271","cityname":"深圳市","adname":"龙华区","address":[]}]}""")
        assertEquals("深圳市 龙华区", a[0].detail); near(a[0].p, LL(22.6121, 114.0242), 60.0)
        assertTrue(Net.amapPoi("""{"status":"0","info":"INVALID_USER_KEY"}""").isEmpty())
        assertEquals("广东省 深圳市 龙华区 民治街道", Net.chineseOrder("深圳北, 民治街道, 龙华区, 深圳市, 广东省, 518110, 中国", "深圳北"))
        assertEquals(2, Net.osrm("""{"code":"Ok","routes":[{"geometry":{"coordinates":[[116.1,39.1],[116.2,39.2]],"type":"LineString"}}]}""").size)
    }

    @Test fun guard() {
        val g = Guard(8000); val set = setOf("cam", "bank")
        assertNull(g.step(listOf("home"), 0, set))
        assertEquals("cam", g.step(listOf("cam"), 600, set))             // opens: at once
        assertEquals("cam", g.step(emptyList(), 60_000, set))             // stays as long as it is open
        assertEquals("cam", g.step(listOf("home"), 61_000, set))          // left: waits
        assertEquals("cam", g.step(emptyList(), 68_900, set))
        assertNull(g.step(emptyList(), 69_000, set))                      // then carries on
        assertEquals("cam", g.step(listOf("cam"), 70_000, set))
        g.step(listOf("home"), 71_000, set)
        assertEquals("cam", g.step(listOf("cam"), 75_000, set))           // back in time: the wait starts over
        g.step(listOf("home"), 80_000, set); assertEquals("cam", g.step(emptyList(), 87_900, set))
        assertEquals("bank", g.step(listOf("bank"), 88_500, set))         // straight into another chosen app
        g.skip(set); assertEquals("bank", g.step(emptyList(), 89_000, set)) // "carry on" can't override an open one
        g.step(listOf("self"), 90_000, set); g.skip(set); assertNull(g.step(emptyList(), 90_600, set))
        assertEquals("cam", g.step(listOf("cam", "home"), 91_000, set))   // a visit shorter than one look still counts
        assertNull(g.step(emptyList(), 91_600, setOf("bank")))            // taken off the list
        val fresh = Guard(8000); assertEquals("cam", fresh.step(listOf("home", "cam"), 5, set)) // already open when started
        val late = Guard(8000); late.step(listOf("cam"), 5, emptySet()); assertEquals("cam", late.step(emptyList(), 600, set)) // chosen while open
    }
}
