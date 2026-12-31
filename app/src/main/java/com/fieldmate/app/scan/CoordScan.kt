package com.fieldmate.app.scan

import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A piece of text found in a photo: its middle ([x], [y]) and [height] in pixels, and how much it leans in degrees. */
data class ScanText(val text: String, val x: Double, val y: Double, val height: Double, val angle: Double = 0.0)

/**
 * One corner read from the paper. A number that could not be read is null, for the person to fill in.
 * [latDigits] and [lngDigits] say how many decimals the paper gives.
 */
data class ScanPoint(val lat: Double?, val lng: Double?, val latDigits: Int = 7, val lngDigits: Int = 7)

/**
 * Finds latitudes and longitudes in text read from a photo of a paper.
 *
 * Understands decimal degrees (29.607312), degrees-minutes-seconds (29°36'26.3") and degrees with decimal
 * minutes, with or without N/S/E/W, labels ("Lat", "Longitude") and column headings. Other numbers on the
 * paper, such as serial numbers, lengths, areas and dates, are left out.
 */
object CoordScan {
    private enum class Axis { LAT, LNG }
    private class Value(val v: Double, val axis: Axis?, val row: Int, val lettered: Boolean, val digits: Int)

    /** Puts text pieces back into the rows of the paper: straightens a tilted photo, then reads left to right. */
    fun rows(pieces: List<ScanText>): List<String> {
        if (pieces.isEmpty()) return emptyList()
        val lean = Math.toRadians(-median(pieces.map { it.angle }))
        val straight = pieces.map {
            it.copy(x = it.x * cos(lean) - it.y * sin(lean), y = it.x * sin(lean) + it.y * cos(lean))
        }
        val gap = median(straight.map { it.height }) * 0.6
        val rows = mutableListOf<MutableList<ScanText>>()
        straight.sortedBy { it.y }.forEach { p ->
            val row = rows.lastOrNull()
            if (row != null && abs(row.map { it.y }.average() - p.y) < gap) row.add(p) else rows.add(mutableListOf(p))
        }
        return rows.map { r -> r.sortedBy { it.x }.joinToString("  ") { it.text } }
    }

    fun parse(rows: List<String>): List<ScanPoint> {
        // A paper writes N and E either after its numbers or before them. Read it both ways and keep the way that
        // gives more numbers their letter; otherwise one unreadable number would hand its letter to the next one.
        val after = values(rows, lettersFirst = false)
        val before = values(rows, lettersFirst = true)
        val (values, lngFirst) = if (before.first.count { it.lettered } > after.first.count { it.lettered }) before else after
        return pair(values, lngFirst)
    }

    /** The coordinate numbers in the rows, and whether a heading says longitude comes first. */
    private fun values(rows: List<String>, lettersFirst: Boolean): Pair<List<Value>, Boolean> {
        // How many decimals this paper gives, to know when a number was cut in two ("29.6073 12").
        val digits = rows.flatMap { DECIMALS.findAll(it) }.map { it.groupValues[1].length }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 0
        val values = mutableListOf<Value>()
        val labels = ArrayDeque<Axis>()
        var lngFirst = false // a heading row says longitude comes before latitude
        rows.forEachIndexed { n, raw ->
            val whole = CUT.replace(clean(raw)) { m ->
                if (m.groupValues[2].length + m.groupValues[3].length == digits) m.groupValues[1] + m.groupValues[2] + m.groupValues[3] else m.value
            }
            val row = whole.let { if (lettersFirst) dropCornerName(it) else it }
            val found = mutableListOf<Value>()
            var at = 0
            val rowLabels = mutableListOf<Axis>()
            while (at < row.length) {
                val m = TOKEN.find(row, at) ?: break
                at = m.range.last + 1
                if (m.groupValues[1].isNotEmpty()) {
                    val axis = if (m.groupValues[1].startsWith("lat", true)) Axis.LAT else Axis.LNG
                    labels.addLast(axis); rowLabels += axis
                    continue
                }
                val after = if (lettersFirst) null else SUFFIX.matchAt(row, at)
                if (after != null) at = after.range.last + 1
                val letter = (if (lettersFirst) m.groupValues[2] else after?.groupValues?.get(1).orEmpty()).uppercase()
                val number = number(m, letter.isNotEmpty() || labels.isNotEmpty()) ?: continue
                val axis = when (letter) {
                    "N", "S" -> Axis.LAT
                    "E", "W" -> Axis.LNG
                    else -> labels.removeFirstOrNull()
                }
                if (letter.isNotEmpty()) labels.clear()
                val signed = if (letter == "S" || letter == "W") -abs(number) else number
                if (abs(signed) > (if (axis == Axis.LAT) 90.0 else 180.0)) continue
                found += Value(signed, axis, n, letter.isNotEmpty(), m.groupValues[9].substringAfter('.', "0000000").length)
            }
            if (found.isEmpty() && rowLabels.toSet().size == 2) {
                lngFirst = rowLabels.first() == Axis.LNG
                labels.clear()
            }
            values += found
        }
        return values to lngFirst
    }

    /** Indexes of points that lie far away from the rest, usually because a digit was misread. */
    fun farAway(points: List<LatLng?>): Set<Int> {
        val known = points.filterNotNull()
        if (known.size < 4) return emptySet()
        val middle = LatLng(median(known.map { it.lat }), median(known.map { it.lng }))
        val limit = maxOf(500.0, 8 * median(known.map { Geo.distance(it, middle) }))
        return points.indices.filter { i -> points[i]?.let { Geo.distance(it, middle) > limit } == true }.toSet()
    }

    /** Indexes of rows with a number that has clearly fewer decimals than the rest: its last digits were probably missed. */
    fun shorter(rows: List<Pair<String, String>>): Set<Int> {
        fun decimals(t: String) = if ('.' in t) t.substringAfter('.').length else 0
        val all = rows.flatMap { listOf(it.first, it.second) }.filter { it.isNotBlank() }.map(::decimals)
        val usual = all.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return emptySet()
        return rows.indices.filter { i -> rows[i].toList().any { it.isNotBlank() && decimals(it) <= usual - 2 } }.toSet()
    }

    private fun pair(values: List<Value>, lngFirst: Boolean): List<ScanPoint> {
        val out = mutableListOf<ScanPoint>()
        // When the paper has both numbers in one row, a lone number means the other one could not be read:
        // it must never be joined with a number of the next corner.
        val sameRowOnly = values.groupBy { it.row }.any { (_, v) -> v.size >= 2 }
        var i = 0
        var lastPairRow = -1
        while (i < values.size) {
            val a = values[i]
            val b = values.getOrNull(i + 1)?.takeIf { (it.row == a.row || !sameRowOnly) && (it.axis == null || it.axis != a.axis) }
            if (b == null) {
                val lng = a.axis == Axis.LNG || (a.axis == null && abs(a.v) > 90)
                // The same corner written a second way in the same row is already in the list.
                if (a.row != lastPairRow) out += if (lng) ScanPoint(null, a.v, lngDigits = a.digits) else ScanPoint(a.v, null, latDigits = a.digits)
                i++
                continue
            }
            val aIsLng = when {
                a.axis != null -> a.axis == Axis.LNG
                b.axis != null -> b.axis == Axis.LAT
                abs(a.v) > 90 -> true
                abs(b.v) > 90 -> false
                else -> lngFirst
            }
            val p = if (aIsLng) ScanPoint(b.v, a.v, b.digits, a.digits) else ScanPoint(a.v, b.v, a.digits, b.digits)
            val last = out.lastOrNull()
            val repeated = a.row == lastPairRow && last?.lat != null && last.lng != null && p.lat != null && p.lng != null &&
                abs(last.lat - p.lat) < 1e-4 && abs(last.lng - p.lng) < 1e-4
            if (!repeated && (p.lat == null || abs(p.lat) <= 90)) out += p
            lastPairRow = a.row
            i += 2
        }
        return out
    }

    // ---- Reading numbers ----

    private const val DEG = "°"
    private const val SEC = "(?:\"|'')"
    /** 1 label · 2 letter before · 3-5 degrees minutes seconds · 6-8 with dashes or spaces · 9 decimal degrees. */
    private val TOKEN = Regex(
        "\\b(lat(?:itude)?|long(?:itude)?|lon|lng)\\b" +
            "|(?:(?<![A-Za-z])([NSEW])\\s*[:.]?\\s*)?(?<![\\d.])(?:" +
            "(-?\\d{1,3})\\s*$DEG\\s*(\\d{1,2}(?:\\.\\d+)?)\\s*'(?!')(?:\\s*(\\d{1,2}(?:\\.\\d+)?)\\s*(?:$SEC|(?=\\s*[NSEW]\\b)))?" +
            "|(\\d{1,3})[- ](\\d{2})[- ](\\d{2}(?:\\.\\d+)?)(?![\\d-])" +
            "|(?<![°'\"?])(-?\\d{1,3}\\.\\d{3,})(?![\\d.])\\s*$DEG?)",
        RegexOption.IGNORE_CASE,
    )
    private val SUFFIX = Regex("\\s*([NSEW])(?![A-Za-z])", RegexOption.IGNORE_CASE)

    /** The number in degrees, or null when it is some other number. [named] = a letter or label says it is a coordinate. */
    private fun number(m: MatchResult, named: Boolean): Double? {
        val g = m.groupValues
        fun dms(d: String, min: String, s: String): Double? {
            val mm = min.toDouble(); val ss = s.ifEmpty { "0" }.toDouble()
            if (mm >= 60 || ss >= 60) return null
            val v = abs(d.toDouble()) + mm / 60 + ss / 3600
            return if (d.startsWith("-")) -v else v
        }
        return when {
            g[3].isNotEmpty() -> dms(g[3], g[4], g[5])
            // 29-36-26.34: only with decimals in the seconds or a letter, because dates look the same.
            g[6].isNotEmpty() -> if ('.' in g[8] || named) dms(g[6], g[7], g[8]) else null
            // Lengths and areas have 2 or 3 decimals; coordinates of a corner have at least 4 (3 with a letter or label).
            else -> g[9].takeIf { named || it.substringAfter('.').length >= 4 }?.toDoubleOrNull()
        }
    }

    private val DECIMALS = Regex("(?<![\\d.])\\d{1,3}\\.(\\d{4,})(?![\\d.])")
    private val CUT = Regex("(?<![\\d.])(\\d{1,3}\\.)(\\d{2,}) (\\d{1,5})(?![\\d.])")
    private val LETTER = Regex("(?<![A-Za-z])[NSEW](?![A-Za-z])", RegexOption.IGNORE_CASE)

    /** Corners are often named A, B, C, D, E: an "E" at the start of a row is East only if every number has its own letter. */
    private fun dropCornerName(row: String): String {
        val first = LETTER.find(row)?.takeIf { row.substring(0, it.range.first).isBlank() } ?: return row
        val numbers = TOKEN.findAll(row).filter { it.groupValues[1].isEmpty() }.toList()
        val count = numbers.count { number(it, false) != null }.takeIf { it > 0 } ?: numbers.count { number(it, true) != null }
        return if (LETTER.findAll(row).count() == count) row else row.substring(first.range.last + 1)
    }

    /** Repairs what text recognition often gets wrong in numbers and signs. */
    private fun clean(raw: String): String {
        var s = raw.replace(Regex("[−–—]"), "-")
            .replace(Regex("[ºᵒ˚]"), DEG)
            .replace(Regex("[’‘′`´]"), "'")
            .replace(Regex("[”“″]"), "\"")
        // O and l inside a decimal number are 0 and 1.
        s = Regex("(?<![A-Za-z])[0-9OolI|]{1,3}[.,][0-9OolI|]{4,}(?![A-Za-z])").replace(s) { m ->
            if (m.value.count { it.isDigit() } < 4) m.value
            else m.value.map { when (it) { 'O', 'o' -> '0'; 'l', 'I', '|' -> '1'; else -> it } }.joinToString("")
        }
        // 29o36' or 29*36' is 29°36'; 29036' is too, since no angle has that many degrees.
        s = Regex("(\\d)\\s*[oO*]\\s*(?=\\d{1,2}(?:\\.\\d+)?\\s*')").replace(s, "$1$DEG")
        s = Regex("(?<![\\d.])(\\d{1,3})0(\\d{2})(?=\\s*'\\s*\\d)").replace(s, "$1$DEG$2")
        // Missing minute mark or a space inside the seconds: 29°36 27.06", 29°3627.06", 29°36'2 7.06".
        s = Regex("$DEG\\s*(\\d{2}) ?(\\d{2}\\.\\d+)(?=\\s*(?:\"|''|[NSEW]))").replace(s, "$DEG$1'$2")
        s = Regex("(?<=\\d')(\\s*\\d) (\\d\\.\\d+)(?=\\s*(?:\"|''|[NSEW]))").replace(s, "$1$2")
        // A space beside the decimal point ("29. 607312"), but not after a serial number ("1. 29.607312").
        s = Regex("(?<![\\d.])(\\d{2,3})\\.\\s+(\\d{4,}+)(?![.$DEG])").replace(s, "$1.$2")
        s = Regex("(?<![\\d.])(\\d{1,3})\\s+\\.(\\d{4,})").replace(s, "$1.$2")
        // Decimal comma.
        s = Regex("(?<![\\d.])(\\d{1,3}),(\\d{4,})(?![\\d.])").replace(s, "$1.$2")
        return s
    }

    private fun median(v: List<Double>): Double = v.sorted().let { it[it.size / 2] }
}
