package com.fieldmate.app.formats

import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.LatLng

/** A shape read from a file, before it is saved. */
data class ParsedShape(
    val name: String,
    val description: String,
    val type: ShapeType,
    val points: List<LatLng>,
    val folderName: String?,
    val color: Int?,
    val tags: String,
)

/** What an exporter needs to know about one saved shape. */
data class ExportShape(val shape: ShapeEntity, val folder: String?) {
    val name get() = shape.name
    val type get() = shape.shapeType
    val points: List<LatLng> by lazy { shape.latLngs }
    val center: LatLng
        get() = if (points.isEmpty()) LatLng(0.0, 0.0)
        else LatLng(points.sumOf { it.lat } / points.size, points.sumOf { it.lng } / points.size)

    /** Ring closed back to the first point, for formats that need it. */
    val closedRing: List<LatLng>
        get() = if (points.size > 1 && points.first() != points.last()) points + points.first() else points
}
