package com.zlc.shenxing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Which picture is under the pin. The app picks between the first two by itself: Chinese tiles in China, OSM elsewhere. */
enum class Base(val credit: String, val shifted: Boolean) {
    CN("© 高德地图", true), WORLD("© OpenStreetMap · OpenFreeMap", false), SAT("© 高德地图 卫星影像", true)
}

/** All positions going in and out are WGS-84; the map's own coordinates never leave this class. */
class MapCtl(private val ctx: Context, start: Triple<Double, Double, Double>) {
    var map: MapLibreMap? = null; private set
    private var style: Style? = null
    var base by mutableStateOf(Base.CN); private set
    var moving by mutableStateOf(false); private set
    var center by mutableStateOf(LL(start.first, start.second)); private set
    var zoom = start.third; private set
    var onTap: ((LL) -> Unit)? = null
    var onUserMove: (() -> Unit)? = null
    /** Set while a finger moved the map last, so automatic moves don't rename the pinned place. */
    var userMoved = false; private set

    private var dark = false
    private var satellite = false
    private var line: List<LL> = emptyList()
    private var dots: List<LL> = emptyList()
    private var me: LL? = null
    private var meDeg = 0.0
    private var meMoving = false
    private var density = 3f
    /** Zoom still being flown to; gliding along with the dot must not cut that flight short. */
    private var aim: Double? = null

    private fun out(p: LL, b: Base = base) = (if (b.shifted) Coord.toGcj(p) else p).let { LatLng(it.lat, it.lng) }
    private fun into(l: LatLng, b: Base = base) = LL(l.latitude, l.longitude).let { if (b.shifted) Coord.fromGcj(it) else it }

    private fun wanted(p: LL): Base = when {
        Coord.shifted(p) -> if (satellite) Base.SAT else Base.CN
        zoom < 4 -> if (base == Base.SAT) Base.CN else base
        else -> Base.WORLD
    }

    fun attach(m: MapLibreMap, d: Float) {
        map = m; density = d
        m.uiSettings.apply {
            isRotateGesturesEnabled = false; isTiltGesturesEnabled = false; isCompassEnabled = false
            isLogoEnabled = false; isAttributionEnabled = false // credit line is drawn by the app
            isDoubleTapGesturesEnabled = true
        }
        m.setMinZoomPreference(2.0)
        base = wanted(center)
        m.cameraPosition = CameraPosition.Builder().target(out(center)).zoom(zoom).build()
        load()
        m.addOnCameraMoveStartedListener { r ->
            moving = true
            userMoved = r == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE
            if (userMoved) { aim = null; onUserMove?.invoke() }
        }
        m.addOnCameraMoveListener { m.cameraPosition.target?.let { center = into(it); zoom = m.cameraPosition.zoom } }
        m.addOnCameraIdleListener {
            moving = false
            m.cameraPosition.target?.let { center = into(it); zoom = m.cameraPosition.zoom }
            check()
        }
        m.addOnMapClickListener { l -> onTap?.invoke(into(l)); true }
    }

    fun look(dark: Boolean, satellite: Boolean) {
        if (dark == this.dark && satellite == this.satellite) return
        val redo = dark != this.dark
        this.dark = dark; this.satellite = satellite
        if (map != null) check(redo)
    }

    /** Swaps the picture when the pin crossed into or out of China, keeping the same real-world point under it. */
    private fun check(force: Boolean = false) {
        val m = map ?: return
        val w = wanted(center)
        if (w == base && !force) return
        if (w != base) {
            val c = center
            base = w
            m.cameraPosition = CameraPosition.Builder().target(out(c)).zoom(zoom.coerceAtMost(maxZoom(w))).build()
            center = c
        }
        load()
    }

    private fun maxZoom(b: Base) = if (b == Base.WORLD) 19.0 else 18.0

    private fun load() {
        val m = map ?: return
        style = null
        m.setMaxZoomPreference(maxZoom(base))
        val b = when (base) {
            Base.WORLD -> Style.Builder().fromUri(if (dark) "https://tiles.openfreemap.org/styles/dark" else "https://tiles.openfreemap.org/styles/bright")
            else -> Style.Builder().fromJson(raster(base))
        }
        m.setStyle(b) { s ->
            style = s
            if (base == Base.WORLD) chinese(s)
            overlays(s)
        }
    }

    private fun raster(b: Base): String {
        fun tiles(q: String, host: String) = (1..4).joinToString(",") { "\"https://${host}0$it.is.autonavi.com/appmaptile?lang=zh_cn&size=1&$q&x={x}&y={y}&z={z}\"" }
        val night = if (dark) "\"raster-brightness-min\":0.9,\"raster-brightness-max\":0.09,\"raster-hue-rotate\":180,\"raster-contrast\":0.05,\"raster-saturation\":-0.5," else ""
        return if (b == Base.SAT) """{"version":8,"sources":{
            "a":{"type":"raster","tiles":[${tiles("scl=1&style=6", "wprd")}],"tileSize":192,"minzoom":3,"maxzoom":18},
            "t":{"type":"raster","tiles":[${tiles("scl=1&style=8", "wprd")}],"tileSize":192,"minzoom":3,"maxzoom":18}},
            "layers":[{"id":"bg","type":"background","paint":{"background-color":"#1B2630"}},
            {"id":"a","type":"raster","source":"a","paint":{"raster-fade-duration":120${if (dark) ",\"raster-brightness-max\":0.75" else ""}}},
            {"id":"t","type":"raster","source":"t","paint":{"raster-fade-duration":120}}]}"""
        else """{"version":8,"sources":{"a":{"type":"raster","tiles":[${tiles("scl=1&style=7", "wprd")}],"tileSize":128,"minzoom":3,"maxzoom":18}},
            "layers":[{"id":"bg","type":"background","paint":{"background-color":"${if (dark) "#17191C" else "#FCF9F2"}"}},
            {"id":"a","type":"raster","source":"a","paint":{$night"raster-fade-duration":120}}]}"""
    }

    /** Chinese place names first wherever the world map has them. */
    private fun chinese(s: Style) {
        val name = Expression.coalesce(Expression.get("name:zh-Hans"), Expression.get("name:zh"), Expression.get("name"))
        for (l in s.layers) if (l is SymbolLayer) runCatching {
            val f = l.textField
            val t = if (f.isExpression) f.expression.toString() else f.value?.toString() ?: ""
            if ("name" in t) l.setProperties(textField(name))
        }
    }

    private fun overlays(s: Style) {
        s.addImage("arrow", arrow())
        s.addSource(GeoJsonSource("line")); s.addSource(GeoJsonSource("dots")); s.addSource(GeoJsonSource("me")); s.addSource(GeoJsonSource("head"))
        s.addLayer(LineLayer("line-edge", "line").withProperties(lineColor("#FFFFFF"), lineWidth(8f), lineOpacity(.9f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)))
        s.addLayer(LineLayer("line-fill", "line").withProperties(lineColor("#D93A25"), lineWidth(4.5f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)))
        s.addLayer(CircleLayer("dots", "dots").withProperties(circleRadius(5.5f), circleColor("#FFFFFF"), circleStrokeColor("#D93A25"), circleStrokeWidth(3f)))
        s.addLayer(CircleLayer("me-halo", "me").withProperties(circleRadius(24f), circleColor("#1677E5"), circleOpacity(.16f)))
        s.addLayer(SymbolLayer("me-arrow", "head").withProperties(iconImage("arrow"), iconAllowOverlap(true), iconIgnorePlacement(true)))
        s.addLayer(CircleLayer("me-dot", "me").withProperties(circleRadius(8f), circleColor("#1677E5"), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)))
        draw()
    }

    private fun arrow(): Bitmap {
        val n = (56 * density).toInt(); val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val c = n / 2f; val u = density
        Canvas(b).drawPath(Path().apply { moveTo(c, c - 24 * u); lineTo(c + 9 * u, c - 9 * u); quadTo(c, c - 14 * u, c - 9 * u, c - 9 * u); close() },
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1677E5.toInt() })
        b.density = (160 * density).toInt()
        return b
    }

    private fun pt(p: LL) = out(p).let { Point.fromLngLat(it.longitude, it.latitude) }

    private fun draw() {
        val s = style ?: return
        s.getSourceAs<GeoJsonSource>("line")?.setGeoJson(if (line.size > 1) FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(line.map(::pt)))) else FeatureCollection.fromFeatures(emptyList<Feature>()))
        s.getSourceAs<GeoJsonSource>("dots")?.setGeoJson(FeatureCollection.fromFeatures(dots.map { Feature.fromGeometry(pt(it)) }))
        drawMe(s)
    }

    private fun drawMe(s: Style) {
        val p = me
        val none = FeatureCollection.fromFeatures(emptyList<Feature>())
        val at = if (p == null) none else FeatureCollection.fromFeature(Feature.fromGeometry(pt(p)))
        s.getSourceAs<GeoJsonSource>("me")?.setGeoJson(at)
        s.getLayerAs<SymbolLayer>("me-arrow")?.setProperties(iconRotate(meDeg.toFloat()))
        s.getSourceAs<GeoJsonSource>("head")?.setGeoJson(if (meMoving) at else none)
    }

    fun setLine(l: List<LL>, d: List<LL>) { if (l != line || d != dots) { line = l; dots = d; style?.let { draw() } } }
    fun setMe(p: LL?, deg: Double, moving: Boolean) {
        if (p == me && deg == meDeg && moving == meMoving) return
        me = p; meDeg = deg; meMoving = moving; style?.let(::drawMe)
    }

    /** Flies to a place. [z] null keeps the zoom. */
    fun goto(p: LL, z: Double? = null, animate: Boolean = true) {
        val m = map
        if (m == null) { center = p; if (z != null) zoom = z; return }
        val tz = z ?: zoom
        val w = wanted(p)
        val far = Geo.dist(center, p) > 400_000 || w != base
        if (far || !animate) {
            if (w != base) { base = w; m.cameraPosition = CameraPosition.Builder().target(out(p)).zoom(tz).build(); center = p; zoom = tz; load() }
            else m.moveCamera(CameraUpdateFactory.newLatLngZoom(out(p), tz))
        } else { aim = tz; m.animateCamera(CameraUpdateFactory.newLatLngZoom(out(p), tz), 380) }
    }

    /** Smooth glide used while following the moving dot. */
    fun glide(p: LL) {
        val m = map ?: return
        val z = aim
        if (z != null && Math.abs(z - zoom) < .02) aim = null
        m.easeCamera(if (z != null) CameraUpdateFactory.newLatLngZoom(out(p), z) else CameraUpdateFactory.newLatLng(out(p)), 260, false)
    }
    fun nudge(p: LL) { map?.animateCamera(CameraUpdateFactory.newLatLng(out(p)), 260) }
    fun zoomBy(d: Double) {
        val m = map ?: return
        val z = ((aim ?: zoom) + d).coerceIn(2.0, maxZoom(base)); aim = z
        m.animateCamera(CameraUpdateFactory.zoomTo(z), 220)
    }

    /** Fits a route between the top bar and the bottom card. */
    fun fit(l: List<LL>, top: Int, bottom: Int, side: Int) {
        val m = map ?: return
        if (l.size < 2) return
        val w = wanted(l.first())
        if (w != base) { base = w; load() }
        val b = LatLngBounds.Builder().includes(l.map { out(it) }).build()
        m.getCameraForLatLngBounds(b, intArrayOf(side, top, side, bottom))?.let { c ->
            m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(c).zoom(c.zoom.coerceAtMost(17.0)).padding(0.0, 0.0, 0.0, 0.0).build().let { shiftFor(m, it, top, bottom) }), 420)
        }
    }

    // the pin sits in the middle of the full screen, so move the target down by half the difference of the covered edges
    private fun shiftFor(m: MapLibreMap, c: CameraPosition, top: Int, bottom: Int): CameraPosition {
        val t = c.target ?: return c
        val scale = 512.0 * density * Math.pow(2.0, c.zoom) // px per world
        val sin = Math.sin(Math.toRadians(t.latitude))
        val y = .5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI) + (bottom - top) / 2.0 / scale
        val lat = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * y))))
        return CameraPosition.Builder(c).target(LatLng(lat, t.longitude)).build()
    }

    fun detach() { map = null; style = null }
    fun screen(p: LL): PointF? = map?.projection?.toScreenLocation(out(p))
}

@Composable
fun MapHost(ctl: MapCtl, modifier: Modifier = Modifier, texture: Boolean = false) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember {
        MapLibre.getInstance(ctx.applicationContext)
        MapView(ctx, MapLibreMapOptions.createFromAttributes(ctx).textureMode(texture)
            .camera(CameraPosition.Builder().target(LatLng(ctl.center.lat, ctl.center.lng)).zoom(ctl.zoom).build())
            .localIdeographFontFamily("sans-serif").foregroundLoadColor(0).attributionGravity(Gravity.BOTTOM)
        ).apply { onCreate(null); getMapAsync { m -> ctl.attach(m, resources.displayMetrics.density) } }
    }
    DisposableEffect(owner) {
        var level = 0 // 1 started, 2 resumed
        fun up(to: Int) { while (level < to) { level++; if (level == 1) view.onStart() else view.onResume() } }
        fun down(to: Int) { while (level > to) { if (level == 2) view.onPause() else view.onStop(); level-- } }
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> up(1); Lifecycle.Event.ON_RESUME -> up(2)
                Lifecycle.Event.ON_PAUSE -> down(1); Lifecycle.Event.ON_STOP -> down(0)
                else -> {}
            }
        }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); down(0); ctl.detach(); view.onDestroy() }
    }
    AndroidView({ view }, modifier)
}
