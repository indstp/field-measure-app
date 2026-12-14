package com.fieldmate.app.ui.map

import android.graphics.drawable.GradientDrawable
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.LatLng
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/** Owns the osmdroid overlays used to draw the shape being measured. */
class MapOverlays(private val map: MapView) {
    var onTap: (LatLng) -> Unit = {}
    var onVertexMoved: (Int, LatLng) -> Unit = { _, _ -> }

    private val events = MapEventsOverlay(object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
            onTap(LatLng(p.latitude, p.longitude)); return true
        }
        override fun longPressHelper(p: GeoPoint): Boolean = false
    })

    private val polygon = Polygon(map).apply {
        setOnClickListener { _, _, _ -> false }
        outlinePaint.strokeWidth = 6f
    }
    private val polyline = Polyline(map).apply {
        setOnClickListener { _, _, _ -> false }
        outlinePaint.strokeWidth = 8f
    }
    private val markers = mutableListOf<Marker>()
    private var location: MyLocationNewOverlay? = null

    init {
        map.overlays.add(events)
        map.overlays.add(polygon)
        map.overlays.add(polyline)
    }

    fun enableLocation() {
        if (location != null) return
        val overlay = MyLocationNewOverlay(GpsMyLocationProvider(map.context), map)
        overlay.enableMyLocation()
        location = overlay
        map.overlays.add(overlay)
        map.invalidate()
    }

    /** Moves the map to the user's position (now, or as soon as the first GPS fix arrives). */
    fun goToMyLocation() {
        val overlay = location ?: return
        val here = overlay.myLocation
        if (here != null) {
            map.controller.animateTo(here, 18.0, 800L)
        } else {
            overlay.runOnFirstFix {
                map.post { overlay.myLocation?.let { map.controller.animateTo(it, 18.0, 800L) } }
            }
        }
    }

    fun render(mode: ShapeType, points: List<LatLng>, color: Int) {
        val geo = points.map { GeoPoint(it.lat, it.lng) }
        polygon.setPoints(if (mode == ShapeType.AREA && geo.size >= 3) geo else emptyList())
        polygon.outlinePaint.color = color
        polygon.fillPaint.color = (color and 0x00FFFFFF) or 0x44000000
        polyline.setPoints(if (mode == ShapeType.DISTANCE || (mode == ShapeType.AREA && geo.size == 2)) geo else emptyList())
        polyline.outlinePaint.color = color

        markers.forEach { map.overlays.remove(it) }
        markers.clear()
        geo.forEachIndexed { index, gp ->
            val marker = Marker(map).apply {
                position = gp
                isDraggable = true
                setOnMarkerClickListener { _, _ -> true }
                if (mode != ShapeType.POINT) {
                    icon = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(android.graphics.Color.WHITE)
                        setStroke(6, color)
                        setSize(40, 40)
                    }
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
                setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                    override fun onMarkerDrag(marker: Marker) {}
                    override fun onMarkerDragStart(marker: Marker) {}
                    override fun onMarkerDragEnd(marker: Marker) {
                        onVertexMoved(index, LatLng(marker.position.latitude, marker.position.longitude))
                    }
                })
            }
            markers.add(marker)
            map.overlays.add(marker)
        }
        map.invalidate()
    }

    fun fitTo(points: List<LatLng>) {
        if (points.isEmpty()) return
        val action = {
            if (points.size == 1) {
                map.controller.setZoom(18.0)
                map.controller.setCenter(GeoPoint(points[0].lat, points[0].lng))
            } else {
                val box = BoundingBox.fromGeoPoints(points.map { GeoPoint(it.lat, it.lng) })
                map.zoomToBoundingBox(box, false, 120)
            }
        }
        if (map.width == 0 || map.height == 0) {
            map.addOnFirstLayoutListener { _, _, _, _, _ -> action() }
        } else action()
    }
}
