package com.fieldmate.app.geo

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** One number the user types for a ready-made shape. */
enum class SizeField(val label: String, val isLength: Boolean, val min: Double, val max: Double, val start: Double) {
    // Lengths are in metres.
    WIDTH("Width", true, 0.1, 100_000.0, 9.0),
    LENGTH("Length", true, 0.1, 100_000.0, 12.0),
    SIDE("Side", true, 0.1, 100_000.0, 10.0),
    RADIUS("Radius", true, 0.1, 100_000.0, 5.0),
    ROAD("Road between rows", true, 0.0, 1_000.0, 0.0),
    COLUMNS("Plots side by side", false, 1.0, 20.0, 4.0),
    ROWS("Rows", false, 1.0, 20.0, 2.0),
    SIDES("Number of sides", false, 3.0, 12.0, 6.0),
    TIPS("Number of points", false, 3.0, 12.0, 5.0),
    ANGLE("Angle", false, 1.0, 359.0, 90.0),
}

/** The ready-made shapes, in the order the picker shows them. [TEXT] is words on the map and has no outline. */
enum class ReadyShape(val label: String, vararg val fields: SizeField) {
    RECTANGLE("Rectangle", SizeField.WIDTH, SizeField.LENGTH),
    SQUARE("Square", SizeField.SIDE),
    CIRCLE("Circle", SizeField.RADIUS),
    PLOTS("Plots", SizeField.WIDTH, SizeField.LENGTH, SizeField.COLUMNS, SizeField.ROWS, SizeField.ROAD),
    ELLIPSE("Ellipse", SizeField.WIDTH, SizeField.LENGTH),
    SECTOR("Sector", SizeField.RADIUS, SizeField.ANGLE),
    POLYGON("Polygon", SizeField.SIDES, SizeField.SIDE),
    STAR("Star", SizeField.TIPS, SizeField.RADIUS),
    ARROW("Arrow", SizeField.WIDTH, SizeField.LENGTH),
    TEXT("Text");

    /** Curved outlines are drawn with many short sides, which are not real corners. */
    val curved: Boolean get() = this == CIRCLE || this == ELLIPSE || this == SECTOR
}

/** A ready-made shape of a known size, placed on the map but not yet turned into corners. */
data class ShapeDraft(
    val kind: ReadyShape,
    val sizes: Map<SizeField, Double>,
    val center: LatLng,
    /** Degrees clockwise from north. */
    val turn: Double = 0.0,
) {
    /** Metres east and north of [center], before turning. */
    data class Spot(val x: Double, val y: Double)

    private fun size(f: SizeField) = (sizes[f] ?: f.start).coerceIn(f.min, f.max)
    private fun count(f: SizeField) = size(f).toInt()

    /** Closed outlines on the map: one, or one for every plot (left to right, front row first). */
    val outlines: List<List<LatLng>> by lazy { local().map { o -> o.map(::place) } }

    /** The outline around everything, for touching and zooming. */
    val frame: List<LatLng> by lazy {
        if (kind == ReadyShape.PLOTS) box(gridWidth(), gridLength()).map(::place) else outlines.first()
    }

    private fun gridWidth() = count(SizeField.COLUMNS) * size(SizeField.WIDTH)
    private fun gridLength() = count(SizeField.ROWS) * size(SizeField.LENGTH) + (count(SizeField.ROWS) - 1) * size(SizeField.ROAD)

    /** The outlines in metres around the middle, not turned. */
    fun local(): List<List<Spot>> = when (kind) {
        ReadyShape.RECTANGLE -> listOf(box(size(SizeField.WIDTH), size(SizeField.LENGTH)))
        ReadyShape.SQUARE -> listOf(box(size(SizeField.SIDE), size(SizeField.SIDE)))
        ReadyShape.CIRCLE -> listOf(oval(size(SizeField.RADIUS), size(SizeField.RADIUS)))
        ReadyShape.ELLIPSE -> listOf(oval(size(SizeField.WIDTH) / 2, size(SizeField.LENGTH) / 2))
        ReadyShape.PLOTS -> {
            val w = size(SizeField.WIDTH); val l = size(SizeField.LENGTH); val step = l + size(SizeField.ROAD)
            val left = -gridWidth() / 2; val front = -gridLength() / 2
            (0 until count(SizeField.ROWS)).flatMap { r ->
                (0 until count(SizeField.COLUMNS)).map { c ->
                    box(w, l, left + c * w + w / 2, front + r * step + l / 2)
                }
            }
        }
        ReadyShape.SECTOR -> {
            val angle = Math.toRadians(size(SizeField.ANGLE))
            val n = ceil(angle / ARC_STEP).toInt().coerceAtLeast(1)
            val r = size(SizeField.RADIUS) * sameArea(angle / n)
            // Opens to the north, half on each side.
            listOf(listOf(Spot(0.0, 0.0)) + (0..n).map { i -> polar(r, -angle / 2 + angle * i / n) })
        }
        ReadyShape.POLYGON -> {
            val n = count(SizeField.SIDES)
            val r = size(SizeField.SIDE) / (2 * sin(PI / n))
            // Half a step, so that a flat side faces north and south for even numbers.
            listOf((0 until n).map { polar(r, 2 * PI * it / n + if (n % 2 == 0) PI / n else 0.0) })
        }
        ReadyShape.STAR -> {
            val n = count(SizeField.TIPS); val r = size(SizeField.RADIUS)
            listOf((0 until 2 * n).map { polar(if (it % 2 == 0) r else r * 0.4, PI * it / n) })
        }
        ReadyShape.ARROW -> {
            val w = size(SizeField.WIDTH) / 2; val top = size(SizeField.LENGTH) / 2
            val neck = top - min(w * 2, top); val shaft = w * 0.45
            listOf(listOf(
                Spot(0.0, top), Spot(w, neck), Spot(shaft, neck), Spot(shaft, -top),
                Spot(-shaft, -top), Spot(-shaft, neck), Spot(-w, neck),
            ))
        }
        ReadyShape.TEXT -> listOf(emptyList())
    }

    private fun box(w: Double, l: Double, x: Double = 0.0, y: Double = 0.0) = listOf(
        Spot(x - w / 2, y - l / 2), Spot(x + w / 2, y - l / 2), Spot(x + w / 2, y + l / 2), Spot(x - w / 2, y + l / 2),
    )

    private fun oval(a: Double, b: Double): List<Spot> {
        val k = sameArea(ARC_STEP)
        return (0 until ROUND_SIDES).map { polar(k, it * ARC_STEP).let { p -> Spot(p.x * a, p.y * b) } }
    }

    private fun polar(r: Double, bearing: Double) = Spot(r * sin(bearing), r * cos(bearing))

    /** Turns a local spot and puts it at its true distance and direction from the centre. */
    private fun place(s: Spot): LatLng {
        val d = hypot(s.x, s.y)
        if (d == 0.0) return center
        val bearing = atan2(s.x, s.y) + Math.toRadians(turn)
        val a = d / Geo.EARTH_RADIUS_M
        val lat = Math.toRadians(center.lat)
        val lat2 = asin((sin(lat) * cos(a) + cos(lat) * sin(a) * cos(bearing)).coerceIn(-1.0, 1.0))
        val lng2 = Math.toRadians(center.lng) + atan2(sin(bearing) * sin(a) * cos(lat), cos(a) - sin(lat) * sin(lat2))
        return LatLng(Math.toDegrees(lat2), (Math.toDegrees(lng2) + 540) % 360 - 180)
    }

    companion object {
        /** More plots than this at once would make the map slow. */
        const val MAX_PLOTS = 100
        private const val ROUND_SIDES = 72
        private const val ARC_STEP = 2 * PI / ROUND_SIDES

        /** How much bigger a many-sided outline must be to hold exactly the area of the round one. */
        private fun sameArea(step: Double) = sqrt(step / sin(step))

        /**
         * Fewer corners for a line drawn with a finger: drops those within [tolerance] metres of the
         * straight line between the ones kept.
         */
        fun simplify(path: List<LatLng>, tolerance: Double): List<LatLng> {
            if (path.size < 3) return path
            val o = path.first(); val perDeg = Math.toRadians(1.0) * Geo.EARTH_RADIUS_M; val cosLat = cos(Math.toRadians(o.lat))
            val p = path.map { Spot((it.lng - o.lng) * perDeg * cosLat, (it.lat - o.lat) * perDeg) }
            val keep = BooleanArray(p.size).also { it[0] = true; it[p.size - 1] = true }
            val todo = ArrayDeque(listOf(0 to p.size - 1))
            while (todo.isNotEmpty()) {
                val (a, b) = todo.removeLast()
                val far = (a + 1 until b).maxByOrNull { away(p[it], p[a], p[b]) } ?: continue
                if (away(p[far], p[a], p[b]) <= tolerance) continue
                keep[far] = true
                todo.add(a to far); todo.add(far to b)
            }
            return path.filterIndexed { i, _ -> keep[i] }
        }

        private fun away(p: Spot, a: Spot, b: Spot): Double {
            val dx = b.x - a.x; val dy = b.y - a.y
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0.0, 1.0)
            return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
        }
    }
}
