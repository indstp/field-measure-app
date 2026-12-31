package com.fieldmate.app.geo

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(val lat: Double, val lng: Double)

/** Measurements on the Earth's surface (spherical model, accurate enough for fields). */
object Geo {
    private const val EARTH_RADIUS_M = 6371008.8

    private fun rad(deg: Double) = Math.toRadians(deg)

    /** Great-circle distance between two points, in metres. */
    fun distance(a: LatLng, b: LatLng): Double {
        val dLat = rad(b.lat - a.lat)
        val dLng = rad(b.lng - a.lng)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(rad(a.lat)) * cos(rad(b.lat)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Direction from [a] to [b] in degrees clockwise from true north, 0 to 360. */
    fun bearing(a: LatLng, b: LatLng): Double {
        val dLng = rad(b.lng - a.lng)
        val y = sin(dLng) * cos(rad(b.lat))
        val x = cos(rad(a.lat)) * sin(rad(b.lat)) - sin(rad(a.lat)) * cos(rad(b.lat)) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Length of an open path, in metres. */
    fun pathLength(points: List<LatLng>): Double =
        points.zipWithNext().sumOf { (a, b) -> distance(a, b) }

    /** Perimeter of a closed polygon, in metres. */
    fun perimeter(points: List<LatLng>): Double {
        if (points.size < 2) return 0.0
        if (points.size == 2) return distance(points[0], points[1])
        return pathLength(points) + distance(points.last(), points.first())
    }

    /** Area of a closed polygon, in square metres. */
    fun area(points: List<LatLng>): Double {
        if (points.size < 3) return 0.0
        var total = 0.0
        for (i in points.indices) {
            val p1 = points[i]
            val p2 = points[(i + 1) % points.size]
            total += rad(p2.lng - p1.lng) * (2 + sin(rad(p1.lat)) + sin(rad(p2.lat)))
        }
        return abs(total * EARTH_RADIUS_M * EARTH_RADIUS_M / 2.0)
    }
}
