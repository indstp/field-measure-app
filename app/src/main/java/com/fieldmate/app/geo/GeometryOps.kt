package com.fieldmate.app.geo

import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.Geometry
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Polygon
import org.locationtech.jts.operation.polygonize.Polygonizer
import kotlin.math.cos

/**
 * Polygon tools (merge, split, trim) using JTS in local metre coordinates, which is accurate
 * for fields up to several kilometres across.
 */
object GeometryOps {
    private val gf = GeometryFactory()

    private class Frame(val lat0: Double, val lng0: Double) {
        val kx = 111_320.0 * cos(Math.toRadians(lat0))
        val ky = 110_574.0
        fun to(p: LatLng) = Coordinate((p.lng - lng0) * kx, (p.lat - lat0) * ky)
        fun from(c: Coordinate) = LatLng(c.y / ky + lat0, c.x / kx + lng0)
    }

    private fun frameFor(points: List<LatLng>) =
        Frame(points.sumOf { it.lat } / points.size, points.sumOf { it.lng } / points.size)

    private fun polygon(f: Frame, pts: List<LatLng>): Polygon {
        val coords = (pts + pts.first()).map { f.to(it) }.toTypedArray()
        return gf.createPolygon(coords).buffer(0.0).let { g ->
            // buffer(0) repairs self-intersections; keep the biggest piece.
            if (g is Polygon) g else largestPolygon(g) ?: gf.createPolygon(coords)
        }
    }

    private fun largestPolygon(g: Geometry): Polygon? =
        (0 until g.numGeometries).map { g.getGeometryN(it) }.filterIsInstance<Polygon>().maxByOrNull { it.area }

    private fun ring(f: Frame, p: Polygon): List<LatLng> =
        p.exteriorRing.coordinates.dropLast(1).map { f.from(it) }

    sealed interface Result {
        data class One(val points: List<LatLng>) : Result
        data class Many(val pieces: List<List<LatLng>>) : Result
        data class Failed(val reason: String) : Result
    }

    /** Joins two fields that touch or overlap into one outline. */
    fun merge(a: List<LatLng>, b: List<LatLng>): Result {
        if (a.size < 3 || b.size < 3) return Result.Failed("Both shapes must be fields")
        val f = frameFor(a + b)
        val pa = polygon(f, a); val pb = polygon(f, b)
        // Tiny buffer so fields that only share an edge still join.
        val u = pa.buffer(0.05).union(pb.buffer(0.05)).buffer(-0.05)
        return when {
            u is Polygon -> Result.One(ring(f, u))
            u.numGeometries == 1 && u.getGeometryN(0) is Polygon -> Result.One(ring(f, u.getGeometryN(0) as Polygon))
            else -> Result.Failed("These fields don't touch or overlap, so they can't be merged into one field")
        }
    }

    /** Cuts a field along a line drawn across it. */
    fun split(field: List<LatLng>, line: List<LatLng>): Result {
        if (field.size < 3 || line.size < 2) return Result.Failed("Draw a line across the field")
        val f = frameFor(field)
        val poly = polygon(f, field)
        // Extend the line a little so it fully crosses the boundary.
        val c = line.map { f.to(it) }
        val first = c.first(); val second = c[1]; val last = c.last(); val beforeLast = c[c.size - 2]
        fun extend(from: Coordinate, to: Coordinate): Coordinate {
            val dx = to.x - from.x; val dy = to.y - from.y
            val len = Math.hypot(dx, dy).takeIf { it > 0 } ?: return to
            return Coordinate(to.x + dx / len * 2.0, to.y + dy / len * 2.0)
        }
        val coords = listOf(extend(second, first)) + c + listOf(extend(beforeLast, last))
        val cut = gf.createLineString(coords.toTypedArray())
        val noded = poly.boundary.union(cut)
        val polygonizer = Polygonizer()
        polygonizer.add(noded)
        @Suppress("UNCHECKED_CAST")
        val pieces = (polygonizer.polygons as Collection<Polygon>)
            .filter { poly.contains(it.interiorPoint) && it.area > 0.5 }
            .sortedByDescending { it.area }
        return if (pieces.size < 2) Result.Failed("The line must cross the field from one side to the other")
        else Result.Many(pieces.map { ring(f, it) })
    }

    /** Removes the parts of a field that overlap other fields. */
    fun trim(field: List<LatLng>, others: List<List<LatLng>>): Result {
        if (field.size < 3) return Result.Failed("Only fields can be trimmed")
        val f = frameFor(field)
        var g: Geometry = polygon(f, field)
        var touched = false
        for (o in others) {
            if (o.size < 3) continue
            val p = polygon(f, o)
            if (g.intersects(p) && g.intersection(p).area > 0.01) {
                g = g.difference(p); touched = true
            }
        }
        if (!touched) return Result.Failed("This field doesn't overlap any other saved field")
        val polys = (0 until g.numGeometries).map { g.getGeometryN(it) }.filterIsInstance<Polygon>().filter { it.area > 0.5 }
            .sortedByDescending { it.area }
        return when {
            polys.isEmpty() -> Result.Failed("Nothing would be left of this field")
            polys.size == 1 -> Result.One(ring(f, polys[0]))
            else -> Result.Many(polys.map { ring(f, it) })
        }
    }

    fun overlaps(a: List<LatLng>, b: List<LatLng>): Boolean {
        if (a.size < 3 || b.size < 3) return false
        val f = frameFor(a)
        return polygon(f, a).buffer(0.05).intersects(polygon(f, b))
    }
}
