package com.fieldmate.app.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Point
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.CoordFormat
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polygon
import com.google.android.gms.maps.model.PolygonOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import com.google.android.gms.maps.model.LatLng as GLatLng

private fun LatLng.g() = GLatLng(lat, lng)
private fun GLatLng.f() = LatLng(latitude, longitude)

/** Remembers where the map was looking between visits to the map screen. */
object LastCamera {
    var center: GLatLng = GLatLng(22.5, 79.0)
    var zoom: Float = 4.5f
    var tilt: Float = 0f
    var bearing: Float = 0f
    /** True once the map has jumped to the user's location after the app started. */
    var located = false
}

/** Where the camera is, for the scale bar and compass. */
data class CameraInfo(val lat: Double = 0.0, val zoom: Float = 4.5f, val tilt: Float = 0f, val bearing: Float = 0f)

/**
 * A FrameLayout around the Google map that can take over a touch gesture before the map sees it.
 * This lets a finger grab a corner immediately (no long-press) while normal touches still pan the map.
 */
class TouchFrame(context: Context) : FrameLayout(context) {
    var onDown: ((MotionEvent) -> Boolean)? = null
    var onDrag: ((MotionEvent) -> Unit)? = null
    private var capturing = false
    /** Where the latest touch began, in pixels. */
    var lastDown: Point? = null
        private set

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            lastDown = Point(ev.x.toInt(), ev.y.toInt())
            capturing = onDown?.invoke(ev) == true
        }
        return capturing
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!capturing) return false
        onDrag?.invoke(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) capturing = false
        return true
    }
}

/** Data the map needs to draw the shape being edited. */
data class EditRender(
    val active: Boolean = false,
    val points: List<LatLng> = emptyList(),
    val type: ShapeType = ShapeType.AREA,
    val color: Int = 0,
    val selected: Int = -1,
    val formatLength: (Double) -> String = { "" },
)

/** Data the map needs to draw saved fields. */
data class SavedRender(
    val shapes: List<ShapeEntity> = emptyList(),
    val hiddenId: Long? = null,
    /** Hides every saved field while something new is measured. */
    val hideAll: Boolean = false,
    val selectedId: Long? = null,
    val subtitle: (ShapeEntity) -> String = { "" },
    /** Changes when units change, so labels are redrawn. */
    val unitsKey: Any? = null,
)

/** A GPS camera photo shown as a pin on the map. */
data class GeoPin(val id: Long, val lat: Double, val lng: Double, val thumb: android.graphics.Bitmap?)

/** Extra things drawn on the map: inspected spot, split line and placemarks. */
data class OverlayRender(
    val inspect: LatLng? = null,
    val splitLine: List<LatLng> = emptyList(),
    val placemarks: List<com.fieldmate.app.data.PlacemarkEntity> = emptyList(),
    val placemarkColor: Int = 0xFF1A73E8.toInt(),
)

/** A ready-made shape being placed, or words being placed ([caption] at [captionAt]). */
data class DraftRender(
    val outlines: List<List<LatLng>> = emptyList(),
    /** Around everything; a finger inside it drags the shape. */
    val frame: List<LatLng> = emptyList(),
    val center: LatLng? = null,
    val color: Int = 0,
    val caption: String = "",
    val captionAt: LatLng? = null,
)

/** The practice field of the measuring lesson: a dashed outline with numbered dots to tap, and a mark to drag a side to. */
data class PracticeRender(
    val outline: List<LatLng> = emptyList(),
    /** Index of the dot to tap next, or -1 when all are tapped. */
    val next: Int = -1,
    val bend: LatLng? = null,
)

interface EditListener {
    /** A tap landed right on corner [index]. */
    fun onSelect(index: Int)
    fun onDragStart()
    fun onDrag(index: Int, p: LatLng)
    fun onInsert(index: Int, p: LatLng)
    fun onMoveStart()
    fun onMoveBy(dLat: Double, dLng: Double)
}

/** Owns the Google map view, draws fields and handles corner editing. */
class MapController(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val icons = MapIcons(density)
    private fun dp(v: Float) = v * density

    val mapView = MapView(
        context,
        GoogleMapOptions()
            .mapToolbarEnabled(false)
            .compassEnabled(false)
            .rotateGesturesEnabled(true)
            .tiltGesturesEnabled(true)
            .mapType(GoogleMap.MAP_TYPE_HYBRID),
    )
    val view = TouchFrame(context).apply { addView(mapView) }

    // ---- Magnifier: a zoomed copy of the map around the corner being dragged ----
    private val magMap = MapView(
        context,
        GoogleMapOptions()
            .mapToolbarEnabled(false).compassEnabled(false).zoomControlsEnabled(false)
            .scrollGesturesEnabled(false).zoomGesturesEnabled(false).rotateGesturesEnabled(false).tiltGesturesEnabled(false)
            // Its own surface must draw above the main map's surface.
            .zOrderOnTop(true).mapType(GoogleMap.MAP_TYPE_HYBRID),
    )
    private var mag: GoogleMap? = null
    private var magLine: Polyline? = null
    private var magCross: Marker? = null
    private val magText = android.widget.TextView(context).apply {
        setTextColor(android.graphics.Color.WHITE)
        textSize = 11f
        setBackgroundColor(0xB3000000.toInt())
        setPadding(dp(6f).toInt(), dp(3f).toInt(), dp(6f).toInt(), dp(3f).toInt())
        typeface = android.graphics.Typeface.MONOSPACE
    }
    /** The magnifier box (map, crosshair and coordinates). Shown only while a corner is dragged. */
    val magnifierView = android.widget.LinearLayout(context).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setBackgroundColor(android.graphics.Color.WHITE)
        val b = dp(3f).toInt()
        setPadding(b, b, b, b)
        addView(magMap, android.widget.LinearLayout.LayoutParams(dp(150f).toInt(), dp(150f).toInt()))
        addView(magText, android.widget.LinearLayout.LayoutParams(dp(150f).toInt(), android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
        visibility = android.view.View.INVISIBLE
    }
    /** Tells the screen to show the magnifier on the left (true), right (false) or hide it (null). */
    var onMagnifier: (Boolean?) -> Unit = {}
    private var magShownLeft: Boolean? = null
    private var dragOrigin: LatLng? = null

    private var map: GoogleMap? = null
    private var whenReady = mutableListOf<(GoogleMap) -> Unit>()

    var onTap: (LatLng, Long?) -> Unit = { _, _ -> }
    var onLongPress: (LatLng) -> Unit = {}
    var onPlacemarkTap: (Long) -> Unit = {}
    var onGeoPhotoTap: (Long) -> Unit = {}
    var onCamera: (CameraInfo) -> Unit = {}
    var onPlacemarkMoved: (Long, LatLng) -> Unit = { _, _ -> }
    var editListener: EditListener? = null
    /** When true, dragging anywhere moves the whole shape being edited. */
    var moveMode: Boolean = false

    private var edit = EditRender()
    private var saved = SavedRender()
    private var layer: MapLayer = MapLayer.HYBRID
    private var locationEnabled = false

    init {
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isZoomControlsEnabled = false
            m.uiSettings.isMyLocationButtonEnabled = false
            m.uiSettings.isMapToolbarEnabled = false
            m.uiSettings.isCompassEnabled = false
            m.isBuildingsEnabled = true
            m.mapType = layer.googleType
            m.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition(LastCamera.center, LastCamera.zoom, LastCamera.tilt, LastCamera.bearing)
                )
            )
            reportCamera(m)
            m.setOnCameraMoveListener { reportCamera(m) }
            m.setOnMapClickListener { p ->
                val at = m.projection.toScreenLocation(p)
                if (editingCorners) onEditTap(m, at.x.toFloat(), at.y.toFloat(), false) else onTap(p.f(), hitSaved(p))
            }
            m.setOnMarkerClickListener { mk ->
                val tag = mk.tag
                if (tag is String && tag.startsWith("pm:")) {
                    tag.removePrefix("pm:").toLongOrNull()?.let(onPlacemarkTap)
                } else if (tag == "practice-bend") {
                    // The drag-to mark of the measuring lesson is only a guide.
                } else if (tag is String && tag.startsWith("gp:")) {
                    tag.removePrefix("gp:").toLongOrNull()?.let(onGeoPhotoTap)
                } else {
                    val id = tag as? Long
                    // Use the spot that was touched, not the marker's own position: snapping to it would
                    // stack corners on top of each other. Only the lesson's numbered dots pull the tap in.
                    val at = if (tag == "practice") null else view.lastDown
                    if (at != null && editingCorners) onEditTap(m, at.x.toFloat(), at.y.toFloat(), false)
                    else onTap((at?.let { m.projection.fromScreenLocation(it) } ?: mk.position).f(), id ?: hitSaved(mk.position))
                }
                true
            }
            m.setOnMapLongClickListener { p -> onLongPress(p.f()) }
            m.setOnMarkerDragListener(object : GoogleMap.OnMarkerDragListener {
                override fun onMarkerDragStart(mk: Marker) {}
                override fun onMarkerDrag(mk: Marker) {}
                override fun onMarkerDragEnd(mk: Marker) {
                    val tag = mk.tag as? String ?: return
                    tag.removePrefix("pm:").toLongOrNull()?.let { onPlacemarkMoved(it, mk.position.f()) }
                }
            })
            m.setOnCameraIdleListener { reportCamera(m); drawSaved(); drawEdit() }
            drawOverlays()
            drawGeoPins()
            drawPractice()
            drawDraft()
            if (locationEnabled) enableLocation()
            whenReady.forEach { it(m) }
            whenReady.clear()
            drawSaved(); drawEdit()
        }
        magMap.getMapAsync { g ->
            mag = g
            g.uiSettings.setAllGesturesEnabled(false)
            g.uiSettings.isMapToolbarEnabled = false
            g.mapType = layer.googleType
        }
        view.onDown = ::onTouchDown
        view.onDrag = ::onTouchDrag
    }

    private fun withMap(action: (GoogleMap) -> Unit) {
        val m = map
        if (m != null) action(m) else whenReady.add(action)
    }

    // ---- Lifecycle passthrough ----
    fun onCreate() { mapView.onCreate(Bundle()); magMap.onCreate(Bundle()) }
    fun onStart() { mapView.onStart(); magMap.onStart() }
    fun onResume() { mapView.onResume(); magMap.onResume() }
    fun onPause() { mapView.onPause(); magMap.onPause() }
    fun onStop() { mapView.onStop(); magMap.onStop() }
    fun onDestroy() {
        rememberCamera()
        mapView.onDestroy()
        magMap.onDestroy()
    }

    fun rememberCamera() {
        map?.cameraPosition?.let {
            LastCamera.center = it.target; LastCamera.zoom = it.zoom
            LastCamera.tilt = it.tilt; LastCamera.bearing = it.bearing
        }
    }

    private fun reportCamera(m: GoogleMap) {
        val c = m.cameraPosition
        onCamera(CameraInfo(c.target.latitude, c.zoom, c.tilt, c.bearing))
    }

    /** Switches between a flat top-down map and a tilted 3D view. */
    fun toggle3D() = withMap { m ->
        val c = m.cameraPosition
        val next = if (c.tilt > 5f) CameraPosition(c.target, c.zoom, 0f, c.bearing)
        else CameraPosition(c.target, maxOf(c.zoom, 16.5f), 60f, c.bearing)
        m.animateCamera(CameraUpdateFactory.newCameraPosition(next), 700, null)
    }

    /** Turns the map back to north-up and flat. */
    fun resetNorth() = withMap { m ->
        val c = m.cameraPosition
        m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition(c.target, c.zoom, 0f, 0f)), 500, null)
    }

    fun goTo(p: LatLng, zoom: Float = 17f) = withMap { m ->
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(p.g(), zoom), 900, null)
    }

    // ---- Camera and layers ----
    fun setLayer(newLayer: MapLayer) {
        layer = newLayer
        map?.mapType = newLayer.googleType
        mag?.mapType = newLayer.googleType
    }

    fun zoomIn() = withMap { it.animateCamera(CameraUpdateFactory.zoomIn()) }
    fun zoomOut() = withMap { it.animateCamera(CameraUpdateFactory.zoomOut()) }

    fun fitTo(points: List<LatLng>) = withMap { m ->
        if (points.isEmpty()) return@withMap
        if (points.size == 1) {
            m.animateCamera(CameraUpdateFactory.newLatLngZoom(points[0].g(), 18f))
            return@withMap
        }
        val b = LatLngBounds.builder()
        points.forEach { b.include(it.g()) }
        val bounds = b.build()
        val w = mapView.width
        val h = mapView.height
        if (w > 0 && h > 0) {
            val pad = (minOf(w, h) * 0.15f).toInt()
            m.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, w, h, pad))
        } else {
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(bounds.center, 16f))
        }
    }

    /** Where [p] is on the map view, in pixels, or null before the map is ready. */
    fun toScreen(p: LatLng): androidx.compose.ui.geometry.Offset? {
        val m = map ?: return null
        val pt = m.projection.toScreenLocation(p.g())
        return androidx.compose.ui.geometry.Offset(pt.x.toFloat(), pt.y.toFloat())
    }

    /**
     * Frames [points] in the top part of the map, leaving the bottom free for the lesson card
     * and toolbar: the bounds are stretched downwards before fitting.
     */
    fun fitAbove(points: List<LatLng>) {
        if (points.size < 2) return fitTo(points)
        val minLat = points.minOf { it.lat }; val maxLat = points.maxOf { it.lat }
        fitTo(points + LatLng(minLat - (maxLat - minLat) * 0.9, points.first().lng))
    }

    // ---- Location ----
    @SuppressLint("MissingPermission")
    fun enableLocation() {
        locationEnabled = true
        map?.let { runCatching { it.isMyLocationEnabled = true } }
    }

    /**
     * True while the camera must stay where it is (the measuring lesson's practice field is on screen):
     * automatic moves, such as flying to the user's location when the app opens, are skipped.
     */
    var cameraLocked: () -> Boolean = { false }

    /**
     * Finds the current position (last known, or waits for a fresh fix), moves there and reports it.
     * An [automatic] move (not asked for by a tap) is skipped while [cameraLocked].
     */
    @SuppressLint("MissingPermission")
    fun goToMyLocation(automatic: Boolean = false, then: ((LatLng) -> Unit)? = null) {
        val lm = context.getSystemService(LocationManager::class.java) ?: return
        val go: (Location) -> Unit = { loc ->
            val p = GLatLng(loc.latitude, loc.longitude)
            if (!(automatic && cameraLocked())) withMap { m ->
                val zoom = maxOf(m.cameraPosition.zoom, 18f)
                m.animateCamera(CameraUpdateFactory.newLatLngZoom(p, zoom))
            }
            then?.invoke(LatLng(loc.latitude, loc.longitude))
        }
        val recent = runCatching {
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull()
        val fresh = recent != null && System.currentTimeMillis() - recent.time < 60_000
        if (recent != null && (fresh || then == null)) {
            go(recent)
            if (fresh) return
        }
        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                lm.removeUpdates(this)
                go(location)
            }
        }
        runCatching { lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper()) }
    }

    // ---- Saved fields ----
    private class SavedObjects(
        val updatedAt: Long,
        val color: Int,
        val polygon: Polygon?,
        val polyline: Polyline?,
        val pin: Marker?,
        val label: Marker?,
        var labelKey: String = "",
    ) {
        fun remove() { polygon?.remove(); polyline?.remove(); pin?.remove(); label?.remove() }
    }

    private val savedObjects = HashMap<Long, SavedObjects>()
    private val pointsCache = HashMap<Long, Pair<Long, List<LatLng>>>()

    private fun pointsOf(s: ShapeEntity): List<LatLng> {
        val c = pointsCache[s.id]
        if (c != null && c.first == s.updatedAt) return c.second
        return s.latLngs.also { pointsCache[s.id] = s.updatedAt to it }
    }

    fun renderSaved(r: SavedRender) {
        val old = saved
        if (r.shapes === old.shapes && r.hiddenId == old.hiddenId && r.hideAll == old.hideAll && r.selectedId == old.selectedId &&
            r.unitsKey == old.unitsKey && map != null && savedObjects.isNotEmpty() == r.shapes.isNotEmpty()
        ) return
        saved = r
        drawSaved()
    }

    private fun drawSaved() {
        val m = map ?: return
        val r = saved
        val ids = r.shapes.map { it.id }.toSet()
        savedObjects.keys.filter { it !in ids }.forEach { savedObjects.remove(it)?.remove() }
        val zoom = m.cameraPosition.zoom
        for (s in r.shapes) {
            val pts = pointsOf(s)
            if (pts.isEmpty()) continue
            var o = savedObjects[s.id]
            if (o == null || o.updatedAt != s.updatedAt || o.color != s.color) {
                o?.remove()
                val g = pts.map { it.g() }
                val polygon = if (s.shapeType == ShapeType.AREA && g.size >= 3) m.addPolygon(
                    PolygonOptions().addAll(g).strokeWidth(dp(2.5f)).strokeColor(s.color)
                        .fillColor((s.color and 0x00FFFFFF) or 0x66000000).zIndex(1f)
                ) else null
                val polyline = if (s.shapeType == ShapeType.DISTANCE) m.addPolyline(
                    PolylineOptions().addAll(g).width(dp(3f)).color(s.color).zIndex(1f)
                ) else null
                val pin = if (s.shapeType == ShapeType.POINT) m.addMarker(
                    MarkerOptions().position(g[0]).icon(icons.point(s.color)).anchor(0.5f, 0.5f).zIndex(2f)
                )?.also { it.tag = s.id } else null
                val center = if (s.shapeType == ShapeType.POINT) g[0] else GLatLng(
                    pts.sumOf { it.lat } / pts.size, pts.sumOf { it.lng } / pts.size,
                )
                val label = m.addMarker(
                    MarkerOptions().position(center).anchor(0.5f, if (s.shapeType == ShapeType.POINT) -0.4f else 0.5f)
                        .icon(icons.fieldLabel(s.name, r.subtitle(s))).zIndex(3f)
                )?.also { it.tag = s.id }
                o = SavedObjects(s.updatedAt, s.color, polygon, polyline, pin, label, s.name + "\u0000" + r.subtitle(s))
                savedObjects[s.id] = o
            }
            val visible = !r.hideAll && s.id != r.hiddenId
            val selected = s.id == r.selectedId
            o.polygon?.apply {
                isVisible = visible
                strokeColor = if (selected) 0xFFD32F2F.toInt() else s.color
                strokeWidth = dp(if (selected) 4f else 2.5f)
                fillColor = (s.color and 0x00FFFFFF) or (if (selected) 0x88000000.toInt() else 0x66000000)
            }
            o.polyline?.apply {
                isVisible = visible
                color = if (selected) 0xFFD32F2F.toInt() else s.color
            }
            o.pin?.isVisible = visible
            o.label?.let { label ->
                val key = s.name + "\u0000" + r.subtitle(s)
                if (key != o.labelKey) { label.setIcon(icons.fieldLabel(s.name, r.subtitle(s))); o.labelKey = key }
                label.isVisible = visible && (zoom >= 13.5f || selected)
            }
        }
    }

    /** Finds the saved field under a map position, smallest area first. */
    private fun hitSaved(p: GLatLng): Long? {
        val m = map ?: return null
        val pj = m.projection
        val tap = pj.toScreenLocation(p)
        val x = tap.x.toFloat(); val y = tap.y.toFloat()
        return saved.shapes.filter { it.id != saved.hiddenId }.filter { s ->
            val pts = pointsOf(s)
            if (pts.isEmpty()) return@filter false
            val px = pts.map { pj.toScreenLocation(it.g()) }
            when (s.shapeType) {
                ShapeType.AREA -> px.size >= 3 && pointInPolygon(x, y, px)
                ShapeType.DISTANCE -> px.zipWithNext().any { (a, b) -> segmentDistance(x, y, a, b) < dp(16f) }
                ShapeType.POINT -> hypot(x - px[0].x, y - px[0].y) < dp(24f)
            }
        }.minByOrNull { if (it.shapeType == ShapeType.AREA) it.areaSqM else -1.0 }?.id
    }

    // ---- Editing ----
    private var editPolygon: Polygon? = null
    private var editPolyline: Polyline? = null
    private val vertexMarkers = mutableListOf<Marker>()
    private val vertexIconKey = mutableListOf<String>()
    private val midMarkers = mutableListOf<Marker>()
    private val labelMarkers = mutableListOf<Marker>()
    private val labelTexts = mutableListOf<String>()
    private var handleMarker: Marker? = null

    fun renderEdit(r: EditRender) {
        edit = r
        drawEdit()
    }

    private fun clearEdit() {
        editPolygon?.remove(); editPolygon = null
        editPolyline?.remove(); editPolyline = null
        vertexMarkers.forEach { it.remove() }; vertexMarkers.clear(); vertexIconKey.clear()
        midMarkers.forEach { it.remove() }; midMarkers.clear()
        labelMarkers.forEach { it.remove() }; labelMarkers.clear(); labelTexts.clear()
        handleMarker?.remove(); handleMarker = null
    }

    private fun edges(points: List<LatLng>, type: ShapeType): List<Pair<Int, Int>> = when {
        type == ShapeType.POINT || points.size < 2 -> emptyList()
        type == ShapeType.AREA && points.size >= 3 -> points.indices.map { it to (it + 1) % points.size }
        else -> (0 until points.size - 1).map { it to it + 1 }
    }

    private fun drawEdit() {
        val m = map ?: return
        val r = edit
        if (!r.active || r.points.isEmpty()) { clearEdit(); return }
        val g = r.points.map { it.g() }
        val fill = (r.color and 0x00FFFFFF) or 0x55000000

        // Outline and fill.
        if (r.type == ShapeType.AREA && g.size >= 3) {
            val poly = editPolygon ?: m.addPolygon(PolygonOptions().addAll(g).zIndex(10f)).also { editPolygon = it }
            poly.points = g
            poly.strokeColor = r.color; poly.fillColor = fill; poly.strokeWidth = dp(3f)
        } else { editPolygon?.remove(); editPolygon = null }
        val wantLine = r.type == ShapeType.DISTANCE || (r.type == ShapeType.AREA && g.size == 2)
        if (wantLine && g.size >= 2) {
            val line = editPolyline ?: m.addPolyline(PolylineOptions().addAll(g).zIndex(10f)).also { editPolyline = it }
            line.points = g
            line.color = r.color; line.width = dp(3f)
        } else { editPolyline?.remove(); editPolyline = null }

        // Corners.
        while (vertexMarkers.size > g.size) { vertexMarkers.removeAt(vertexMarkers.size - 1).remove(); vertexIconKey.removeAt(vertexIconKey.size - 1) }
        g.forEachIndexed { i, p ->
            val sel = i == r.selected
            val key = if (r.type == ShapeType.POINT) "p${r.color}" else "v${r.color}$sel"
            val icon = if (r.type == ShapeType.POINT) icons.point(r.color) else icons.vertex(r.color, sel)
            if (i >= vertexMarkers.size) {
                val mk = m.addMarker(MarkerOptions().position(p).icon(icon).anchor(0.5f, 0.5f).zIndex(20f)) ?: return
                mk.tag = "edit"
                vertexMarkers.add(mk); vertexIconKey.add(key)
            } else {
                val mk = vertexMarkers[i]
                if (mk.position != p) mk.position = p
                if (vertexIconKey[i] != key) { mk.setIcon(icon); vertexIconKey[i] = key }
            }
        }

        // Midpoint dots and side lengths.
        val pj = m.projection
        val screen = g.map { pj.toScreenLocation(it) }
        val edges = edges(r.points, r.type)
        while (midMarkers.size > edges.size) midMarkers.removeAt(midMarkers.size - 1).remove()
        while (labelMarkers.size > edges.size) { labelMarkers.removeAt(labelMarkers.size - 1).remove(); labelTexts.removeAt(labelTexts.size - 1) }
        edges.forEachIndexed { k, (a, b) ->
            val mid = GLatLng((g[a].latitude + g[b].latitude) / 2, (g[a].longitude + g[b].longitude) / 2)
            val pa = screen[a]; val pb = screen[b]
            val len = hypot((pb.x - pa.x).toFloat(), (pb.y - pa.y).toFloat())
            if (k >= midMarkers.size) {
                val mk = m.addMarker(MarkerOptions().position(mid).icon(icons.midpoint(r.color)).anchor(0.5f, 0.5f).zIndex(15f)) ?: return
                mk.tag = "edit"
                midMarkers.add(mk)
            }
            midMarkers[k].apply { position = mid; isVisible = len > dp(EditTouch.MIN_SIDE) }

            // A line also shows which way each part goes. Sides of a field keep short labels; their directions are in the list.
            val text = r.formatLength(Geo.distance(r.points[a], r.points[b])) +
                if (r.type == ShapeType.DISTANCE) " · " + CoordFormat.degrees(Geo.bearing(r.points[a], r.points[b])) else ""
            var angle = Math.toDegrees(atan2((pb.y - pa.y).toDouble(), (pb.x - pa.x).toDouble())).toFloat()
            if (angle > 90f) angle -= 180f
            if (angle < -90f) angle += 180f
            if (k >= labelMarkers.size) {
                val mk = m.addMarker(
                    MarkerOptions().position(mid).icon(icons.edgeLabel(text)).anchor(0.5f, 1.5f).zIndex(12f).flat(false)
                ) ?: return
                mk.tag = "edit"
                labelMarkers.add(mk); labelTexts.add(text)
            }
            labelMarkers[k].apply {
                position = mid
                rotation = angle
                if (labelTexts[k] != text) { setIcon(icons.edgeLabel(text)); labelTexts[k] = text }
                isVisible = len > icons.edgeLabelWidth(text) + dp(36f)
            }
        }

        // Move handle beside the selected corner.
        if (r.type != ShapeType.POINT && r.selected in g.indices) {
            val pos = g[r.selected]
            val h = handleMarker ?: m.addMarker(
                MarkerOptions().position(pos).icon(icons.handle())
                    .anchor(icons.handleAnchor, icons.handleAnchor).zIndex(25f)
            )?.also { it.tag = "edit"; handleMarker = it }
            h?.position = pos
        } else { handleMarker?.remove(); handleMarker = null }
    }

    // ---- Inspect pin, split line and placemarks ----
    private var overlays = OverlayRender()
    private var inspectMarker: Marker? = null
    private var splitPolyline: Polyline? = null
    private val splitMarkers = mutableListOf<Marker>()
    private val placemarkMarkers = HashMap<Long, Pair<Marker, String>>()

    fun renderOverlays(r: OverlayRender) {
        if (r == overlays && map != null) return
        overlays = r
        drawOverlays()
    }

    private fun drawOverlays() {
        val m = map ?: return
        val r = overlays
        // Inspected spot.
        if (r.inspect != null) {
            val mk = inspectMarker ?: m.addMarker(
                MarkerOptions().position(r.inspect.g()).icon(icons.inspectPin()).anchor(0.5f, 1f).zIndex(40f)
            )?.also { it.tag = "inspect"; inspectMarker = it }
            mk?.position = r.inspect.g()
        } else { inspectMarker?.remove(); inspectMarker = null }

        // Split line.
        val g = r.splitLine.map { it.g() }
        if (g.size >= 2) {
            val line = splitPolyline ?: m.addPolyline(
                PolylineOptions().addAll(g).color(0xFFD32F2F.toInt()).width(dp(3f)).zIndex(30f)
                    .pattern(listOf(com.google.android.gms.maps.model.Dash(dp(12f)), com.google.android.gms.maps.model.Gap(dp(8f))))
            ).also { splitPolyline = it }
            line.points = g
        } else { splitPolyline?.remove(); splitPolyline = null }
        while (splitMarkers.size > g.size) splitMarkers.removeAt(splitMarkers.size - 1).remove()
        g.forEachIndexed { i, p ->
            if (i >= splitMarkers.size) {
                m.addMarker(MarkerOptions().position(p).icon(icons.vertex(0xFFD32F2F.toInt(), false)).anchor(0.5f, 0.5f).zIndex(31f))
                    ?.also { it.tag = "split"; splitMarkers.add(it) }
            } else splitMarkers[i].position = p
        }

        // Placemarks.
        val ids = r.placemarks.map { it.id }.toSet()
        placemarkMarkers.keys.filter { it !in ids }.forEach { placemarkMarkers.remove(it)?.first?.remove() }
        for (pm in r.placemarks) {
            val pos = GLatLng(pm.lat, pm.lng)
            val existing = placemarkMarkers[pm.id]
            if (existing == null) {
                val mk = m.addMarker(
                    MarkerOptions().position(pos).icon(icons.placemark(pm.name, r.placemarkColor))
                        .anchor(icons.placemarkAnchorX, 1f).zIndex(35f).draggable(true)
                ) ?: continue
                mk.tag = "pm:${pm.id}"
                placemarkMarkers[pm.id] = mk to pm.name
            } else {
                val (mk, name) = existing
                if (mk.position != pos) mk.position = pos
                if (name != pm.name) {
                    mk.setIcon(icons.placemark(pm.name, r.placemarkColor))
                    mk.setAnchor(icons.placemarkAnchorX, 1f)
                    placemarkMarkers[pm.id] = mk to pm.name
                }
            }
        }
    }

    // ---- Measuring lesson practice field ----
    private var practice = PracticeRender()
    private var practiceLine: Polyline? = null
    private val practiceDots = mutableListOf<Marker>()
    private var practiceBend: Marker? = null
    private var practiceDrawnNext = -2

    fun renderPractice(r: PracticeRender) {
        if (r == practice && map != null) return
        practice = r
        drawPractice()
    }

    private fun drawPractice() {
        val m = map ?: return
        val r = practice
        val g = r.outline.map { it.g() }
        if (g.size < 3) {
            practiceLine?.remove(); practiceLine = null
            practiceDots.forEach { it.remove() }; practiceDots.clear()
            practiceBend?.remove(); practiceBend = null
            practiceDrawnNext = -2
            return
        }
        val closed = g + g.first()
        val line = practiceLine ?: m.addPolyline(
            PolylineOptions().addAll(closed).color(0xFFFFD54F.toInt()).width(dp(3f)).zIndex(4f)
                .pattern(listOf(com.google.android.gms.maps.model.Dash(dp(10f)), com.google.android.gms.maps.model.Gap(dp(7f))))
        ).also { practiceLine = it }
        line.points = closed
        // Numbered dots are redrawn when the outline or the next dot changes.
        if (practiceDots.size != g.size || practiceDrawnNext != r.next || practiceDots.zip(g).any { (mk, p) -> mk.position != p }) {
            practiceDots.forEach { it.remove() }; practiceDots.clear()
            g.forEachIndexed { i, p ->
                m.addMarker(
                    MarkerOptions().position(p).icon(practiceIcon(i + 1, i == r.next, i < r.next || r.next < 0))
                        .anchor(0.5f, 0.5f).zIndex(if (i == r.next) 6f else 5f)
                )?.also { it.tag = "practice"; practiceDots.add(it) }
            }
            practiceDrawnNext = r.next
        }
        if (r.bend != null) {
            val mk = practiceBend ?: m.addMarker(
                MarkerOptions().position(r.bend.g()).icon(bendIcon()).anchor(0.5f, 0.5f).zIndex(5f)
            )?.also { it.tag = "practice-bend"; practiceBend = it }
            mk?.position = r.bend.g()
        } else { practiceBend?.remove(); practiceBend = null }
    }

    /** A round dot with a corner number: big and yellow for the one to tap next, faded once tapped. */
    private fun practiceIcon(n: Int, next: Boolean, done: Boolean): com.google.android.gms.maps.model.BitmapDescriptor {
        val r = dp(if (next) 17f else 12f)
        val size = (r * 2 + dp(4f)).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val cx = size / 2f
        p.color = when { next -> 0xFFFFC107.toInt(); done -> 0x66FFFFFF; else -> 0xE6FFF59D.toInt() }
        c.drawCircle(cx, cx, r, p)
        p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = dp(2f); p.color = 0xFF5D4037.toInt()
        c.drawCircle(cx, cx, r, p)
        p.style = android.graphics.Paint.Style.FILL; p.color = 0xFF3E2723.toInt()
        p.textSize = dp(if (next) 15f else 11f); p.textAlign = android.graphics.Paint.Align.CENTER
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(n.toString(), cx, cx - (p.descent() + p.ascent()) / 2, p)
        return com.google.android.gms.maps.model.BitmapDescriptorFactory.fromBitmap(bmp)
    }

    /** An orange ring with a cross: where the lesson asks to drag a side to. */
    private fun bendIcon(): com.google.android.gms.maps.model.BitmapDescriptor {
        val size = dp(34f).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val cx = size / 2f
        p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = dp(3f); p.color = 0xFFFF6D00.toInt()
        c.drawCircle(cx, cx, cx - dp(3f), p)
        c.drawLine(cx, dp(8f), cx, size - dp(8f), p)
        c.drawLine(dp(8f), cx, size - dp(8f), cx, p)
        return com.google.android.gms.maps.model.BitmapDescriptorFactory.fromBitmap(bmp)
    }

    // ---- GPS camera photo pins ----
    private var geoPins: List<GeoPin> = emptyList()
    private val geoMarkers = HashMap<Long, Pair<Marker, Boolean>>()

    fun renderGeoPhotos(pins: List<GeoPin>) {
        if (pins == geoPins && map != null) return
        geoPins = pins
        drawGeoPins()
    }

    private fun drawGeoPins() {
        val m = map ?: return
        val ids = geoPins.map { it.id }.toSet()
        geoMarkers.keys.filter { it !in ids }.forEach { geoMarkers.remove(it)?.first?.remove() }
        for (p in geoPins) {
            val pos = GLatLng(p.lat, p.lng)
            val hasThumb = p.thumb != null
            val existing = geoMarkers[p.id]
            if (existing == null) {
                val mk = m.addMarker(
                    MarkerOptions().position(pos).icon(icons.photoPin(p.id, p.thumb)).anchor(0.5f, 1f).zIndex(8f)
                ) ?: continue
                mk.tag = "gp:${p.id}"
                geoMarkers[p.id] = mk to hasThumb
            } else if (existing.second != hasThumb) {
                existing.first.setIcon(icons.photoPin(p.id, p.thumb))
                geoMarkers[p.id] = existing.first to hasThumb
            }
        }
    }

    // ---- Ready-made shape being placed, and drawing with a finger ----
    private var draft = DraftRender()
    private val draftPolygons = mutableListOf<Polygon>()
    private var draftCenter: Marker? = null
    private var captionMarker: Marker? = null
    private var captionText = ""
    var onDraftMoved: (LatLng) -> Unit = {}
    /** When true, the next one-finger stroke draws an outline and is given to [onDrawn]. */
    var drawMode = false
    var onDrawn: (List<LatLng>) -> Unit = {}
    private val stroke = mutableListOf<Point>()
    private var strokeLine: Polyline? = null
    private var ownGesture = false
    private var draftGrab: GLatLng? = null
    private var draftFrom: LatLng? = null
    private var pinchSpread = 0f
    private var pinchZoom = 0f

    /** Where the middle of the map is now. */
    fun mapCenter(): LatLng = (map?.cameraPosition?.target ?: LastCamera.center).f()

    fun renderDraft(r: DraftRender) {
        if (r == draft && map != null) return
        draft = r
        drawDraft()
    }

    private fun drawDraft() {
        val m = map ?: return
        val r = draft
        while (draftPolygons.size > r.outlines.size) draftPolygons.removeAt(draftPolygons.size - 1).remove()
        r.outlines.forEachIndexed { i, o ->
            val g = o.map { it.g() }
            val p = draftPolygons.getOrNull(i) ?: m.addPolygon(PolygonOptions().addAll(g).zIndex(10f)).also { draftPolygons.add(it) }
            p.points = g
            p.strokeColor = r.color; p.strokeWidth = dp(3f); p.fillColor = (r.color and 0x00FFFFFF) or 0x55000000
        }
        // A dot in the middle, so that a shape too small to see from far away can still be found.
        if (r.center != null && r.outlines.isNotEmpty()) {
            val mk = draftCenter ?: m.addMarker(
                MarkerOptions().position(r.center.g()).icon(icons.vertex(r.color, false)).anchor(0.5f, 0.5f).zIndex(20f)
            )?.also { it.tag = "edit"; draftCenter = it }
            mk?.position = r.center.g()
        } else { draftCenter?.remove(); draftCenter = null }
        if (r.captionAt != null && r.caption.isNotEmpty()) {
            if (captionText != r.caption) { captionMarker?.remove(); captionMarker = null; captionText = r.caption }
            val mk = captionMarker ?: m.addMarker(
                MarkerOptions().position(r.captionAt.g()).icon(icons.fieldLabel(r.caption, "")).anchor(0.5f, -0.4f).zIndex(20f)
            )?.also { it.tag = "edit"; captionMarker = it }
            mk?.position = r.captionAt.g()
        } else { captionMarker?.remove(); captionMarker = null; captionText = "" }
    }

    /** Takes the touch when it starts a drawn line, or lands on the shape being placed. */
    private fun beginOwnGesture(m: GoogleMap, e: MotionEvent): Boolean {
        val at = Point(e.x.toInt(), e.y.toInt())
        if (drawMode) {
            stroke.clear(); stroke.add(at)
        } else {
            val c = draft.center ?: return false
            if (draft.outlines.isEmpty()) return false
            val pj = m.projection
            val middle = pj.toScreenLocation(c.g())
            val inside = pointInPolygon(e.x, e.y, draft.frame.map { pj.toScreenLocation(it.g()) })
            if (!inside && hypot(e.x - middle.x, e.y - middle.y) > dp(28f)) return false
            draftGrab = pj.fromScreenLocation(at); draftFrom = c
        }
        downX = e.x; downY = e.y
        dragStarted = false; singleFinger = true
        return true
    }

    private fun spread(e: MotionEvent) = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    private fun onOwnGesture(m: GoogleMap, e: MotionEvent) {
        when (e.actionMasked) {
            // A second finger zooms, as on the rest of the map, and ends the drawing or moving.
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) {
                singleFinger = false
                clearStroke()
                pinchSpread = spread(e); pinchZoom = m.cameraPosition.zoom
            }
            MotionEvent.ACTION_MOVE -> {
                if (!singleFinger) {
                    if (e.pointerCount >= 2 && pinchSpread > 1f) {
                        m.moveCamera(CameraUpdateFactory.zoomTo(pinchZoom + kotlin.math.log2(spread(e).coerceAtLeast(1f) / pinchSpread)))
                    }
                    return
                }
                if (drawMode) {
                    // The points between two screen updates count too, so quick curves stay round.
                    for (h in 0 until e.historySize) extendStroke(e.getHistoricalX(h), e.getHistoricalY(h))
                    extendStroke(e.x, e.y)
                    showStroke(m)
                    return
                }
                if (!dragStarted && abs(e.x - downX) < dp(6f) && abs(e.y - downY) < dp(6f)) return
                dragStarted = true
                val start = draftGrab ?: return
                val from = draftFrom ?: return
                val now = m.projection.fromScreenLocation(Point(e.x.toInt(), e.y.toInt()))
                onDraftMoved(LatLng(from.lat + now.latitude - start.latitude, from.lng + now.longitude - start.longitude))
            }
            MotionEvent.ACTION_UP -> {
                val path = if (singleFinger && drawMode) strokePath(m) else emptyList()
                endOwnGesture()
                if (path.size >= 2) onDrawn(path)
            }
            MotionEvent.ACTION_CANCEL -> endOwnGesture()
        }
    }

    private fun endOwnGesture() {
        ownGesture = false; draftGrab = null; draftFrom = null
        clearStroke()
    }

    private fun extendStroke(x: Float, y: Float) {
        val last = stroke.lastOrNull() ?: return
        if (hypot(x - last.x, y - last.y) >= dp(3f)) stroke.add(Point(x.toInt(), y.toInt()))
    }

    private fun showStroke(m: GoogleMap) {
        if (stroke.size < 2) return
        val g = stroke.map { m.projection.fromScreenLocation(it) }
        val line = strokeLine ?: m.addPolyline(PolylineOptions().addAll(g).width(dp(3f)).color(edit.color).zIndex(12f)).also { strokeLine = it }
        line.points = g
    }

    private fun clearStroke() { stroke.clear(); strokeLine?.remove(); strokeLine = null }

    /** The drawn line with only the corners it needs, or nothing when the finger hardly moved. */
    private fun strokePath(m: GoogleMap): List<LatLng> {
        val first = stroke.firstOrNull() ?: return emptyList()
        if (stroke.none { hypot((it.x - first.x).toFloat(), (it.y - first.y).toFloat()) > dp(24f) }) return emptyList()
        // Coming back to the start closes the field; a second corner there would only be in the way.
        val last = stroke.last()
        if (edit.type == ShapeType.AREA && hypot((last.x - first.x).toFloat(), (last.y - first.y).toFloat()) < dp(16f)) stroke.removeAt(stroke.size - 1)
        val pj = m.projection
        val perPixel = Geo.distance(
            pj.fromScreenLocation(first).f(), pj.fromScreenLocation(Point(first.x + 100, first.y)).f(),
        ) / 100
        return com.fieldmate.app.geo.ShapeDraft.simplify(stroke.map { pj.fromScreenLocation(it).f() }, perPixel * dp(2.5f))
    }

    // ---- Touch handling for dragging ----
    private val touch = EditTouch(density)
    var tapSensitivity: TapSensitivity by touch::sensitivity
    private var grab: EditTouch.Grab? = null
    private var dragIndex = -1
    private var dragStarted = false
    private var dragSlop = 0f
    /** False once a second finger joins, so a pinch never counts as a tap. */
    private var singleFinger = true
    private var downX = 0f
    private var downY = 0f

    /** The edited shape's dots as they are on the screen now. */
    private class ScreenDots(val corners: List<EditTouch.Spot>, val middles: List<EditTouch.Spot?>, val handle: EditTouch.Spot?)

    private fun screenDots(m: GoogleMap): ScreenDots {
        val r = edit
        val pj = m.projection
        val corners = r.points.map { p -> pj.toScreenLocation(p.g()).let { EditTouch.Spot(it.x.toFloat(), it.y.toFloat()) } }
        val middles = edges(r.points, r.type).map { (a, b) ->
            val pa = corners[a]; val pb = corners[b]
            if (hypot(pb.x - pa.x, pb.y - pa.y) <= dp(EditTouch.MIN_SIDE)) null else EditTouch.Spot((pa.x + pb.x) / 2f, (pa.y + pb.y) / 2f)
        }
        val off = icons.handleOffset
        val handle = if (r.type == ShapeType.POINT) null else corners.getOrNull(r.selected)?.let { EditTouch.Spot(it.x + off, it.y + off) }
        return ScreenDots(corners, middles, handle)
    }

    /** True while taps add or pick corners of a shape that already has some. */
    private val editingCorners get() = edit.active && !moveMode && edit.points.isNotEmpty() && edit.type != ShapeType.POINT

    /** Adds a corner to side number [edge], at [at] or in its middle, and returns its index. */
    private fun insertInSide(edge: Int, at: LatLng? = null): Int {
        val (a, b) = edges(edit.points, edit.type)[edge]
        val pa = edit.points[a]; val pb = edit.points[b]
        editListener?.onInsert(a + 1, at ?: LatLng((pa.lat + pb.lat) / 2, (pa.lng + pb.lng) / 2))
        return a + 1
    }

    /** A tap at [x], [y] while editing; nothing was dragged. */
    private fun onEditTap(m: GoogleMap, x: Float, y: Float, heldLong: Boolean) {
        val spot = m.projection.fromScreenLocation(Point(x.toInt(), y.toInt())).f()
        // A marker has one spot: every tap moves it.
        if (edit.type == ShapeType.POINT) { if (heldLong) onLongPress(spot) else onTap(spot, null); return }
        val dots = screenDots(m)
        when (val tap = touch.tap(x, y, dots.corners, dots.middles, edit.type == ShapeType.AREA && edit.points.size >= 3)) {
            is EditTouch.Tap.Pick -> editListener?.onSelect(tap.index)
            is EditTouch.Tap.Insert -> insertInSide(tap.edge, if (tap.onDot) null else spot)
            EditTouch.Tap.Add -> when {
                !heldLong -> onTap(spot, null)
                grab != EditTouch.Grab.Handle -> onLongPress(spot)
            }
        }
    }

    private var moving = false
    private var moveStart: GLatLng? = null

    private fun onTouchDown(e: MotionEvent): Boolean {
        if (drawMode || draft.outlines.isNotEmpty()) {
            ownGesture = map?.let { beginOwnGesture(it, e) } == true
            return ownGesture
        }
        if (moveMode && edit.active && edit.points.isNotEmpty()) {
            val m = map ?: return false
            moveStart = m.projection.fromScreenLocation(Point(e.x.toInt(), e.y.toInt()))
            moving = true
            dragStarted = false
            downX = e.x; downY = e.y
            return true
        }
        val m = map ?: return false
        if (!edit.active || edit.points.isEmpty()) return false
        val dots = screenDots(m)
        val g = touch.grab(e.x, e.y, dots.corners, dots.middles, dots.handle) ?: return false
        grab = g
        downX = e.x; downY = e.y
        dragIndex = -1
        dragStarted = false
        dragSlop = touch.slop(e.x, e.y, g, dots.corners)
        singleFinger = true
        return true
    }

    private fun onTouchDrag(e: MotionEvent) {
        val m = map ?: return
        if (ownGesture) { onOwnGesture(m, e); return }
        if (moving) {
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (e.pointerCount > 1) return
                    if (!dragStarted) {
                        if (abs(e.x - downX) < dp(6f) && abs(e.y - downY) < dp(6f)) return
                        dragStarted = true
                        editListener?.onMoveStart()
                    }
                    val start = moveStart ?: return
                    val now = m.projection.fromScreenLocation(Point(e.x.toInt(), e.y.toInt()))
                    editListener?.onMoveBy(now.latitude - start.latitude, now.longitude - start.longitude)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { moving = false; moveStart = null }
            }
            return
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val g = grab ?: return
                if (e.pointerCount > 1) { singleFinger = false; return }
                if (!dragStarted) {
                    if (!singleFinger || (abs(e.x - downX) < dragSlop && abs(e.y - downY) < dragSlop)) return
                    dragStarted = true
                    when (g) {
                        EditTouch.Grab.Handle -> { dragIndex = edit.selected; editListener?.onDragStart() }
                        is EditTouch.Grab.Corner -> { dragIndex = g.index; editListener?.onDragStart() }
                        is EditTouch.Grab.Middle -> dragIndex = insertInSide(g.edge)
                    }
                }
                val off = if (g == EditTouch.Grab.Handle) icons.handleOffset else 0f
                val p = m.projection.fromScreenLocation(Point((e.x - off).toInt(), (e.y - off).toInt()))
                editListener?.onDrag(dragIndex, p.f())
                updateMagnifier(m, dragIndex, p.f(), e.x)
            }
            MotionEvent.ACTION_POINTER_DOWN -> singleFinger = false
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (e.actionMasked == MotionEvent.ACTION_UP && !dragStarted && singleFinger) {
                    onEditTap(m, downX, downY, e.eventTime - e.downTime >= ViewConfiguration.getLongPressTimeout())
                }
                grab = null; dragIndex = -1; hideMagnifier()
            }
        }
    }

    private fun updateMagnifier(m: GoogleMap, index: Int, p: LatLng, fingerX: Float) {
        val g = mag ?: return
        if (dragOrigin == null) dragOrigin = edit.points.getOrNull(index) ?: p
        val left = fingerX > view.width / 2f
        if (magShownLeft != left) { magShownLeft = left; onMagnifier(left) }
        magnifierView.visibility = android.view.View.VISIBLE
        val cam = m.cameraPosition
        g.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition(p.g(), minOf(cam.zoom + 2.5f, 21f), 0f, cam.bearing)
            )
        )
        val pts = edit.points.toMutableList().also { if (index in it.indices) it[index] = p }
        val ring = if (edit.type == ShapeType.AREA && pts.size > 2) pts + pts.first() else pts
        val line = magLine
        if (line == null) {
            magLine = g.addPolyline(PolylineOptions().addAll(ring.map { it.g() }).color(edit.color or 0xFF000000.toInt()).width(dp(3f)))
        } else {
            line.points = ring.map { it.g() }
            line.color = edit.color or 0xFF000000.toInt()
        }
        val cross = magCross
        if (cross == null) {
            magCross = g.addMarker(
                MarkerOptions().position(p.g()).anchor(0.5f, 0.5f).zIndex(10f)
                    .icon(com.google.android.gms.maps.model.BitmapDescriptorFactory.fromBitmap(crosshairBitmap()))
            )
        } else cross.position = p.g()
        val moved = dragOrigin?.let { Geo.distance(it, p) } ?: 0.0
        magText.text = String.format(java.util.Locale.US, "%.6f, %.6f\nmoved %.1f m", p.lat, p.lng, moved)
    }

    private fun crosshairBitmap(): android.graphics.Bitmap {
        val size = dp(44f).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val half = size / 2f
        val gap = dp(5f)
        val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK; strokeWidth = dp(4f); alpha = 140
        }
        val line = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; strokeWidth = dp(2f)
        }
        listOf(outline, line).forEach { pt ->
            c.drawLine(half, 0f, half, half - gap, pt); c.drawLine(half, half + gap, half, size.toFloat(), pt)
            c.drawLine(0f, half, half - gap, half, pt); c.drawLine(half + gap, half, size.toFloat(), half, pt)
        }
        c.drawCircle(half, half, dp(2f), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF3D00.toInt() })
        return bmp
    }

    private fun hideMagnifier() {
        dragOrigin = null
        if (magShownLeft != null) { magShownLeft = null; onMagnifier(null) }
        magnifierView.visibility = android.view.View.INVISIBLE
    }

    private fun pointInPolygon(x: Float, y: Float, p: List<Point>): Boolean {
        var inside = false
        var j = p.size - 1
        for (i in p.indices) {
            val pi = p[i]; val pj = p[j]
            if ((pi.y > y) != (pj.y > y) && x < (pj.x - pi.x) * (y - pi.y) / (pj.y - pi.y).toFloat() + pi.x) inside = !inside
            j = i
        }
        return inside
    }

    private fun segmentDistance(x: Float, y: Float, a: Point, b: Point): Float {
        val dx = (b.x - a.x).toFloat(); val dy = (b.y - a.y).toFloat()
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((x - a.x) * dx + (y - a.y) * dy) / len2).coerceIn(0f, 1f)
        return hypot(x - (a.x + t * dx), y - (a.y + t * dy))
    }
}
