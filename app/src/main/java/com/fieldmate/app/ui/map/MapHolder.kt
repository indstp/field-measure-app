package com.fieldmate.app.ui.map

import android.content.Context
import android.graphics.Color
import com.fieldmate.app.geo.LatLng
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

/** Owns the osmdroid map view and its layers so the Compose screen stays simple. */
class MapHolder(context: Context) {
    private val density = context.resources.displayMetrics.density

    val map: MapView = MapView(context).apply {
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        isTilesScaledToDpi = true
        minZoomLevel = 3.0
        maxZoomLevel = 21.0
        controller.setZoom(LastCamera.zoom)
        controller.setCenter(LastCamera.center)
    }

    val saved = SavedShapesOverlay(density)
    val edit = EditOverlay(density)
    private var location: MyLocationNewOverlay? = null
    private val labelOverlays = mutableListOf<TilesOverlay>()
    private var layer: MapLayer? = null

    init {
        map.overlays.add(saved)
        map.overlays.add(edit)
    }

    fun setLayer(newLayer: MapLayer) {
        if (newLayer == layer) return
        layer = newLayer
        map.setTileSource(TileSources.base(newLayer))
        labelOverlays.forEach { map.overlays.remove(it); it.onDetach(map) }
        labelOverlays.clear()
        if (newLayer == MapLayer.HYBRID) {
            listOf(TileSources.roads, TileSources.labels).forEachIndexed { i, src ->
                val overlay = TilesOverlay(MapTileProviderBasic(map.context, src), map.context).apply {
                    setLoadingBackgroundColor(Color.TRANSPARENT)
                    setLoadingLineColor(Color.TRANSPARENT)
                }
                labelOverlays.add(overlay)
                map.overlays.add(i, overlay)
            }
        }
        map.invalidate()
    }

    fun enableLocation() {
        if (location != null) return
        val overlay = MyLocationNewOverlay(GpsMyLocationProvider(map.context), map)
        overlay.enableMyLocation()
        location = overlay
        map.overlays.add(overlay)
        map.invalidate()
    }

    fun myLocation(): LatLng? = location?.myLocation?.let { LatLng(it.latitude, it.longitude) }

    /** Moves the map to the user's position (now, or as soon as the first GPS fix arrives). */
    fun goToMyLocation(then: ((LatLng) -> Unit)? = null) {
        val overlay = location ?: return
        val here = overlay.myLocation
        if (here != null) {
            map.controller.animateTo(here, maxOf(map.zoomLevelDouble, 18.0), 600L)
            then?.invoke(LatLng(here.latitude, here.longitude))
        } else {
            overlay.runOnFirstFix {
                map.post {
                    overlay.myLocation?.let {
                        map.controller.animateTo(it, maxOf(map.zoomLevelDouble, 18.0), 600L)
                        then?.invoke(LatLng(it.latitude, it.longitude))
                    }
                }
            }
        }
    }

    fun zoomIn() = map.controller.zoomIn()
    fun zoomOut() = map.controller.zoomOut()

    fun fitTo(points: List<LatLng>) {
        if (points.isEmpty()) return
        val action = {
            if (points.size == 1) {
                map.controller.setZoom(18.0)
                map.controller.setCenter(GeoPoint(points[0].lat, points[0].lng))
            } else {
                val box = BoundingBox.fromGeoPoints(points.map { GeoPoint(it.lat, it.lng) })
                map.zoomToBoundingBox(box, false, (80 * density).toInt())
                if (map.zoomLevelDouble > 19.0) map.controller.setZoom(19.0)
            }
        }
        if (map.width == 0 || map.height == 0) {
            map.addOnFirstLayoutListener { _, _, _, _, _ -> action() }
        } else action()
    }

    fun rememberCamera() {
        LastCamera.center = GeoPoint(map.mapCenter.latitude, map.mapCenter.longitude)
        LastCamera.zoom = map.zoomLevelDouble
    }
}

/** Remembers where the map was looking between visits to the map screen. */
object LastCamera {
    var center: GeoPoint = GeoPoint(22.5, 79.0)
    var zoom: Double = 5.0
}
