package com.fieldmate.app.formats

import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One set of plots on a map PDF, such as the old survey in red and the new one in blue. */
class PlotSet(val color: Int, val count: Int)

/** One plot of a map PDF. [ring] is its outline on the page: x, y, x, y… in points, y up. */
class MapPlot(
    val id: Int, val set: Int, val number: String?, val ring: DoubleArray, val points: List<LatLng>,
    /** Where the number is written on the page. */
    val labelX: Double, val labelY: Double,
) {
    val area: Double = Geo.area(points)
    val perimeter: Double = Geo.perimeter(points)
    val minX = xs().min(); val maxX = xs().max()
    val minY = ys().min(); val maxY = ys().max()

    private fun xs() = ring.indices.step(2).map { ring[it] }
    private fun ys() = ring.indices.step(2).map { ring[it + 1] }

    fun contains(x: Double, y: Double): Boolean =
        x in minX..maxX && y in minY..maxY && PdfPlotReader.inside(ring, x, y)
}

/** The plots found in a map PDF, ready to look up by number or by touching the map. */
class PlotMap(val sets: List<PlotSet>, val plots: List<MapPlot>) {

    /** Plots with exactly this number; when there are none, plots whose number starts with it. */
    fun find(query: String, set: Int? = null): List<MapPlot> {
        val q = normal(query)
        if (q.isEmpty()) return emptyList()
        val candidates = plots.filter { it.number != null && (set == null || it.set == set) }
        // A plot that holds two numbers is named "51, 52" and is found by either.
        fun numbers(p: MapPlot) = p.number!!.split(", ").map { normal(it) }
        return candidates.filter { p -> numbers(p).any { it == q } }
            .ifEmpty { candidates.filter { p -> numbers(p).any { it.startsWith(q) } } }
    }

    /** The plot at a page position in each set. Where plots of one set overlap, the smallest one. */
    fun at(x: Double, y: Double, set: Int? = null): List<MapPlot> =
        plots.filter { (set == null || it.set == set) && it.contains(x, y) }
            .groupBy { it.set }.toSortedMap().values.map { hits -> hits.minBy { it.area } }

    /** Ignores spaces and capitals, and reads १२३ or ১২৩ as 123. */
    private fun normal(s: String) = buildString {
        for (c in s) if (!c.isWhitespace()) append(if (c.isDigit()) Character.digit(c, 10).toString() else c.lowercase())
    }
}

/**
 * Reads plots from a map PDF: a PDF drawn with lines (not a scan) that carries its map location, as
 * ArcGIS, QGIS and similar programs export. Everything happens on the phone.
 */
object PdfPlotReader {

    fun isPdf(bytes: ByteArray): Boolean = PdfObjects.indexOf(if (bytes.size > 1024) bytes.copyOf(1024) else bytes, "%PDF-", 0) >= 0

    fun read(bytes: ByteArray): PlotMap {
        val pdf = PdfObjects(bytes)
        if (pdf.isEncrypted) throw Readers.UnsupportedFile(LOCKED)
        var located = false
        for (page in pdf.pages()) {
            val frames = frames(pdf, page)
            val main = frames.maxByOrNull { it.size } ?: continue
            located = true
            val content = PdfContent(pdf).apply { run(page) }
            // An inset map has its own scale, so only what belongs to the main map is measured.
            fun onMainMap(x: Double, y: Double) = frames.filter { it.contains(x, y) }.minByOrNull { it.size } === main
            val outlines = content.outlines.filter { o -> center(o.ring).let { (x, y) -> onMainMap(x, y) } }
            val texts = content.texts.filter { onMainMap(it.x, it.y) }
            build(outlines, texts, main)?.let { return it }
        }
        throw Readers.UnsupportedFile(if (located) NO_PLOTS else NO_LOCATION)
    }

    const val LOCKED = "This PDF is locked with a password. Please use a copy without a password."
    const val NO_LOCATION = "This PDF has no map location inside, so FieldMate can't measure plots in it."
    const val NO_PLOTS = "FieldMate can't find plot lines in this map PDF. It may be a scanned picture."

    // ---------------- Plots and their numbers ----------------

    private fun build(outlines: List<PdfOutline>, texts: List<PdfText>, frame: Frame): PlotMap? {
        val seen = HashSet<String>()
        val kept = outlines.sortedByDescending { it.stroked }.filter { o ->
            val area = pageArea(o.ring)
            area * frame.metresPerPoint2 >= MIN_PLOT_SQ_M && area < 0.9 * frame.size &&
                // The same outline is often drawn twice, once filled and once as a line.
                seen.add(setKey(o.group, if (o.stroked) o.color else null) + o.ring.asList().chunked(2).map { "%.2f,%.2f".format(java.util.Locale.US, it[0], it[1]) }.sorted())
        }
        val sets = kept.groupBy { setKey(it.group, if (it.stroked) it.color else null) }.values.toList()
        if (sets.isEmpty()) return null
        val labelSets = texts.filter { t -> t.text.length <= 16 && t.text.any { it.isDigit() } }
            .groupBy { setKey(it.group, it.color) }.values.toList()

        // A map can hold two surveys on top of each other, each with its own numbers. The numbers that
        // belong to a set of plots are the ones that put one number in each plot.
        val pairs = sets.indices.flatMap { s ->
            labelSets.indices.map { l ->
                val hits = labelSets[l].map { t -> smallestAt(sets[s], t.x, t.y) }
                val single = hits.filter { it >= 0 }.groupingBy { it }.eachCount().count { it.value == 1 }
                Triple(s, l, single.toDouble() / maxOf(sets[s].size, labelSets[l].size)) to hits
            }
        }.filter { it.first.third > 0 }.sortedByDescending { it.first.third }
        val hitsOf = HashMap<Int, Pair<Int, List<Int>>>()
        val usedLabels = HashSet<Int>()
        for ((pair, hits) in pairs) {
            val (s, l, _) = pair
            if (s in hitsOf || l in usedLabels) continue
            hitsOf[s] = l to hits
            usedLabels += l
        }

        // Sets with numbers come first. Other outlines (village border, buildings) are kept only if nothing is numbered.
        val shown = sets.indices.filter { it in hitsOf }.ifEmpty { sets.indices.toList() }
        val plots = ArrayList<MapPlot>()
        shown.forEachIndexed { index, s ->
            val numbers = HashMap<Int, MutableList<PdfText>>()
            hitsOf[s]?.let { (l, hits) ->
                hits.forEachIndexed { i, plot ->
                    val label = labelSets[l][i]
                    if (plot >= 0) numbers.getOrPut(plot) { mutableListOf() }.let { own -> if (own.none { it.text == label.text }) own += label }
                }
            }
            sets[s].forEachIndexed { i, o ->
                val points = o.ring.indices.step(2).map { frame.toLatLng(o.ring[it], o.ring[it + 1]) }
                val label = numbers[i]
                val (x, y) = label?.first()?.let { it.x to it.y } ?: center(o.ring)
                plots += MapPlot(plots.size, index, label?.joinToString(", ") { it.text }, o.ring, points, x, y)
            }
        }
        val plotSets = shown.map { s -> PlotSet(sets[s].groupingBy { it.color }.eachCount().maxBy { it.value }.key, sets[s].size) }
        return PlotMap(plotSets, plots)
    }

    /** Things on one PDF layer belong together; without layers, things of one colour do. */
    private fun setKey(group: String?, color: Int?) = if (group != null) "g:$group" else "c:$color"

    private fun smallestAt(outlines: List<PdfOutline>, x: Double, y: Double): Int {
        var best = -1
        var bestArea = Double.MAX_VALUE
        outlines.forEachIndexed { i, o ->
            if (inside(o.ring, x, y)) pageArea(o.ring).let { if (it < bestArea) { best = i; bestArea = it } }
        }
        return best
    }

    internal fun inside(ring: DoubleArray, x: Double, y: Double): Boolean {
        var result = false
        var j = ring.size - 2
        for (i in ring.indices step 2) {
            val xi = ring[i]; val yi = ring[i + 1]; val xj = ring[j]; val yj = ring[j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) result = !result
            j = i
        }
        return result
    }

    private fun pageArea(ring: DoubleArray): Double {
        var sum = 0.0
        var j = ring.size - 2
        for (i in ring.indices step 2) { sum += ring[j] * ring[i + 1] - ring[i] * ring[j + 1]; j = i }
        return abs(sum) / 2
    }

    private fun center(ring: DoubleArray): Pair<Double, Double> {
        val xs = ring.indices.step(2).map { ring[it] }
        val ys = ring.indices.step(2).map { ring[it + 1] }
        return (xs.min() + xs.max()) / 2 to (ys.min() + ys.max()) / 2
    }

    // ---------------- Map location ----------------

    /** A map on the page: where it is on paper, and how paper positions turn into latitude and longitude. */
    private class Frame(
        val left: Double, val bottom: Double, val right: Double, val top: Double,
        private val x0: Double, private val y0: Double, private val east: DoubleArray, private val north: DoubleArray,
        private val origin: LatLng, private val perDegree: DoubleArray,
    ) {
        val size = (right - left) * (top - bottom)
        val metresPerPoint2 = abs(east[0] * north[1] - east[1] * north[0])
        fun contains(x: Double, y: Double) = x in left..right && y in bottom..top
        fun toLatLng(x: Double, y: Double): LatLng {
            val dx = x - x0; val dy = y - y0
            val e = east[0] * dx + east[1] * dy + east[2]
            val n = north[0] * dx + north[1] * dy + north[2]
            return LatLng(origin.lat + n / perDegree[0], origin.lng + e / perDegree[1])
        }
    }

    private fun frames(pdf: PdfObjects, page: Map<String, Any?>): List<Frame> =
        pdf.array(page["VP"]).orEmpty().mapNotNull { pdf.dict(it) }.mapNotNull { vp ->
            val measure = pdf.dict(vp["Measure"])?.takeIf { pdf.name(it["Subtype"]) == "GEO" } ?: return@mapNotNull null
            val box = pdf.numbers(vp["BBox"]).takeIf { it.size == 4 } ?: return@mapNotNull null
            val geo = pdf.numbers(measure["GPTS"])
            val paper = pdf.numbers(measure["LPTS"]).ifEmpty { listOf(0.0, 0.0, 0.0, 1.0, 1.0, 1.0, 1.0, 0.0) }
            frame(box, geo, paper, pdf.number(page["UserUnit"]) ?: 1.0)
        }

    private fun frame(box: List<Double>, geo: List<Double>, paper: List<Double>, userUnit: Double): Frame? {
        val n = minOf(geo.size, paper.size) / 2
        if (n < 3) return null
        val left = minOf(box[0], box[2]); val right = maxOf(box[0], box[2])
        val bottom = minOf(box[1], box[3]); val top = maxOf(box[1], box[3])
        val lat = List(n) { geo[2 * it] }
        val lng = List(n) { geo[2 * it + 1] }
        if (lat.any { abs(it) > 90 } || lng.any { abs(it) > 180 } || right <= left || top <= bottom) return null
        val origin = LatLng(lat.average(), lng.average())
        val perDegree = metresPerDegree(origin.lat)
        val e = lng.map { (it - origin.lng) * perDegree[1] }
        val m = lat.map { (it - origin.lat) * perDegree[0] }
        val x = List(n) { left + paper[2 * it] * (right - left) }

        // Programs disagree on whether the frame's corners count from the top or the bottom.
        // A map is never printed as a mirror image, so only one of the two can be right.
        for (fromTop in listOf(false, true)) {
            val y = List(n) { val v = paper[2 * it + 1]; bottom + (if (fromTop) 1 - v else v) * (top - bottom) }
            val x0 = x.average(); val y0 = y.average()
            val dx = x.map { it - x0 }; val dy = y.map { it - y0 }
            var (east, north) = affine(dx, dy, e, m) ?: continue
            if (east[0] * north[1] - east[1] * north[0] <= 0) continue
            // Same scale in both directions is normal; then using that fact averages out rounding.
            val r2 = dx.indices.sumOf { dx[it] * dx[it] + dy[it] * dy[it] }
            var a = dx.indices.sumOf { dx[it] * e[it] + dy[it] * m[it] } / r2
            var b = dx.indices.sumOf { dx[it] * m[it] - dy[it] * e[it] } / r2
            val worst = dx.indices.maxOf { hypot(a * dx[it] - b * dy[it] - e[it], b * dx[it] + a * dy[it] - m[it]) }
            if (worst <= 0.002 * hypot(a, b) * sqrt(r2 / n) * 2) {
                val scale = hypot(a, b)
                val rounded = geo.all { abs(it * 1e5 - Math.round(it * 1e5)) < 1e-4 }
                val k = if (rounded) printedScale(scale, userUnit) / scale else 1.0
                a *= k; b *= k
                east = doubleArrayOf(a, -b, 0.0); north = doubleArrayOf(b, a, 0.0)
            }
            return Frame(left, bottom, right, top, x0, y0, east, north, origin, perDegree)
        }
        return null
    }

    /**
     * Corners rounded to 5 decimals can be half a metre off, which spoils the scale a little. When the
     * scale they give is within 0.2% of a usual one such as 1:1500, the map was printed at that scale.
     */
    private fun printedScale(metresPerPoint: Double, userUnit: Double): Double {
        val paperMetresPerPoint = userUnit * 0.0254 / 72
        val ratio = metresPerPoint / paperMetresPerPoint
        val usual = (2..5).flatMap { p -> listOf(1.0, 1.25, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5, 8.0).map { it * 10.0.pow(p) } } + listOf(1980.0, 3960.0, 7920.0)
        val near = usual.minBy { abs(it / ratio - 1) }
        return if (abs(near / ratio - 1) <= 0.002) near * paperMetresPerPoint else metresPerPoint
    }

    /** Least-squares fit of e = east·(x, y, 1) and n = north·(x, y, 1), for x and y that average zero. */
    private fun affine(x: List<Double>, y: List<Double>, e: List<Double>, n: List<Double>): Pair<DoubleArray, DoubleArray>? {
        val xx = x.sumOf { it * it }; val yy = y.sumOf { it * it }; val xy = x.indices.sumOf { x[it] * y[it] }
        val det = xx * yy - xy * xy
        if (det <= 1e-9 * (xx + yy) * (xx + yy)) return null
        fun fit(v: List<Double>): DoubleArray {
            val vx = x.indices.sumOf { x[it] * v[it] }; val vy = y.indices.sumOf { y[it] * v[it] }
            return doubleArrayOf((vx * yy - vy * xy) / det, (vy * xx - vx * xy) / det, v.average())
        }
        return fit(e) to fit(n)
    }

    /** Length of one degree of latitude and of longitude at [lat], in metres (WGS84). */
    private fun metresPerDegree(lat: Double): DoubleArray {
        val a = 6378137.0
        val e2 = 0.00669437999014
        val w = 1 - e2 * sin(Math.toRadians(lat)).pow(2)
        return doubleArrayOf(Math.toRadians(a * (1 - e2) / w.pow(1.5)), Math.toRadians(a / sqrt(w) * cos(Math.toRadians(lat))))
    }

    /** Smaller outlines are symbols or letters, not land. */
    private const val MIN_PLOT_SQ_M = 2.0
}
