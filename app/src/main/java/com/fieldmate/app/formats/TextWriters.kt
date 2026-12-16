package com.fieldmate.app.formats

import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.UserSettings
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Units
import com.fieldmate.app.geo.Utm
import java.util.Locale

private fun f(v: Double, decimals: Int) = String.format(Locale.US, "%.${decimals}f", v)
private fun coord(v: Double) = f(v, 8)

fun jsonString(s: String): String = buildString {
    append('"')
    for (c in s) when (c) {
        '"' -> append("\\\"")
        '\\' -> append("\\\\")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> if (c < ' ') append(String.format(Locale.US, "\\u%04x", c.code)) else append(c)
    }
    append('"')
}

fun xmlEscape(s: String): String = buildString(s.length) {
    for (c in s) when (c) {
        '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;")
        '"' -> append("&quot;"); '\'' -> append("&apos;")
        else -> append(c)
    }
}

private fun csvCell(s: String): String =
    if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

private fun typeName(t: ShapeType) = when (t) {
    ShapeType.AREA -> "Field"
    ShapeType.DISTANCE -> "Distance"
    ShapeType.POINT -> "Marker"
}

object TextWriters {

    fun wkt(s: ExportShape): String {
        val p = s.points
        return when (s.type) {
            ShapeType.AREA -> "POLYGON ((" + s.closedRing.joinToString(", ") { "${coord(it.lng)} ${coord(it.lat)}" } + "))"
            ShapeType.DISTANCE -> "LINESTRING (" + p.joinToString(", ") { "${coord(it.lng)} ${coord(it.lat)}" } + ")"
            ShapeType.POINT -> "POINT (${coord(p[0].lng)} ${coord(p[0].lat)})"
        }
    }

    fun geoJson(shapes: List<ExportShape>): String {
        val sb = StringBuilder()
        sb.append("{\n\"type\": \"FeatureCollection\",\n\"features\": [\n")
        shapes.forEachIndexed { i, s ->
            val geometry = when (s.type) {
                ShapeType.AREA -> "{\"type\": \"Polygon\", \"coordinates\": [[" +
                    s.closedRing.joinToString(", ") { "[${coord(it.lng)}, ${coord(it.lat)}]" } + "]]}"
                ShapeType.DISTANCE -> "{\"type\": \"LineString\", \"coordinates\": [" +
                    s.points.joinToString(", ") { "[${coord(it.lng)}, ${coord(it.lat)}]" } + "]}"
                ShapeType.POINT -> "{\"type\": \"Point\", \"coordinates\": [${coord(s.points[0].lng)}, ${coord(s.points[0].lat)}]}"
            }
            val sh = s.shape
            val props = listOf(
                "name" to jsonString(sh.name),
                "description" to jsonString(sh.notes),
                "folder" to jsonString(s.folder ?: ""),
                "tags" to jsonString(sh.tags),
                "owner" to jsonString(sh.owner),
                "crop" to jsonString(sh.crop),
                "survey_no" to jsonString(sh.surveyNo),
                "area_sq_m" to f(sh.areaSqM, 2),
                "area_hectare" to f(sh.areaSqM / 10000, 4),
                "area_acre" to f(sh.areaSqM / 4046.8564224, 4),
                "length_m" to f(sh.lengthM, 2),
                "color" to jsonString(String.format(Locale.US, "#%06X", sh.color and 0xFFFFFF)),
            ).joinToString(", ") { (k, v) -> "\"$k\": $v" }
            sb.append("{\"type\": \"Feature\", \"properties\": {").append(props).append("}, \"geometry\": ").append(geometry).append("}")
            if (i < shapes.size - 1) sb.append(',')
            sb.append('\n')
        }
        sb.append("]\n}\n")
        return sb.toString()
    }

    val summaryHeader = listOf(
        "name", "type", "folder", "tags", "notes", "area_sq_m", "area_hectare", "area_acre",
        "perimeter_or_length_m", "center_lat", "center_lng", "points", "wkt",
        "owner", "crop", "survey_no",
    )

    fun summaryRow(s: ExportShape): List<Any> {
        val sh = s.shape
        val c = s.center
        return listOf(
            sh.name, typeName(s.type), s.folder ?: "", sh.tags, sh.notes,
            sh.areaSqM, sh.areaSqM / 10000, sh.areaSqM / 4046.8564224, sh.lengthM,
            c.lat, c.lng, s.points.size, wkt(s),
            sh.owner, sh.crop, sh.surveyNo,
        )
    }

    val cornerHeader = listOf("name", "point_no", "latitude", "longitude")

    fun cornerRows(s: ExportShape): List<List<Any>> =
        s.points.mapIndexed { i, p -> listOf(s.name, i + 1, p.lat, p.lng) }

    private fun csvValue(v: Any): String = when (v) {
        is Double -> f(v, 8).trimEnd('0').trimEnd('.')
        else -> csvCell(v.toString())
    }

    fun csv(shapes: List<ExportShape>): String = buildString {
        append(summaryHeader.joinToString(",")).append("\r\n")
        shapes.forEach { s -> append(summaryRow(s).joinToString(",") { csvValue(it) }).append("\r\n") }
    }

    fun cornersCsv(shapes: List<ExportShape>): String = buildString {
        append(cornerHeader.joinToString(",")).append("\r\n")
        shapes.forEach { s -> cornerRows(s).forEach { row -> append(row.joinToString(",") { csvValue(it) }).append("\r\n") } }
    }

    fun wktFile(shapes: List<ExportShape>): String = shapes.joinToString("\n") { wkt(it) } + "\n"

    /** Human-readable report with areas in several units, side lengths and coordinates. */
    fun report(shapes: List<ExportShape>, settings: UserSettings): String = buildString {
        val units = (listOf(settings.areaUnit) + listOf(AreaUnit.SQ_M, AreaUnit.HECTARE, AreaUnit.ACRE, AreaUnit.BIGHA, AreaUnit.SQ_FT)).distinct()
        shapes.forEachIndexed { idx, s ->
            val sh = s.shape
            if (idx > 0) append("\n----------------------------------------\n\n")
            append(sh.name).append('\n')
            append("Type: ").append(typeName(s.type)).append('\n')
            s.folder?.let { append("Folder: ").append(it).append('\n') }
            if (sh.tags.isNotBlank()) append("Tags: ").append(sh.tags).append('\n')
            if (sh.notes.isNotBlank()) append("Notes: ").append(sh.notes).append('\n')
            when (s.type) {
                ShapeType.AREA -> {
                    append("Area:\n")
                    units.forEach { u -> append("  ").append(Units.formatArea(sh.areaSqM, u, settings.bighaSqFt)).append('\n') }
                    append("Perimeter: ").append(Units.formatDistance(sh.lengthM, settings.distanceUnit)).append('\n')
                }
                ShapeType.DISTANCE -> append("Length: ").append(Units.formatDistance(sh.lengthM, settings.distanceUnit)).append('\n')
                ShapeType.POINT -> Unit
            }
            if (s.type != ShapeType.POINT && s.points.size >= 2) {
                append("Sides:\n")
                val pts = if (s.type == ShapeType.AREA) s.closedRing else s.points
                pts.zipWithNext().forEachIndexed { i, (a, b) ->
                    append("  ").append(i + 1).append(" → ").append(if (i + 2 > s.points.size) 1 else i + 2).append(": ")
                        .append(Units.formatDistance(Geo.distance(a, b), settings.distanceUnit)).append('\n')
                }
            }
            append("Coordinates (latitude, longitude):\n")
            s.points.forEachIndexed { i, p -> append("  ").append(i + 1).append(". ").append(f(p.lat, 7)).append(", ").append(f(p.lng, 7)).append('\n') }
            val c = s.center
            append("Map: https://maps.google.com/?q=").append(f(c.lat, 7)).append(',').append(f(c.lng, 7)).append('\n')
        }
        if (shapes.size > 1) {
            val total = shapes.filter { it.type == ShapeType.AREA }.sumOf { it.shape.areaSqM }
            append("\n========================================\nTotal area of ${shapes.count { it.type == ShapeType.AREA }} field(s): ")
            append(Units.formatArea(total, settings.areaUnit, settings.bighaSqFt)).append('\n')
        }
    }

    /** Short message with a Google Maps link for each shape, for WhatsApp or SMS. */
    fun links(shapes: List<ExportShape>, settings: UserSettings): String = shapes.joinToString("\n\n") { s ->
        val c = s.center
        val measure = when (s.type) {
            ShapeType.AREA -> " — " + Units.formatArea(s.shape.areaSqM, settings.areaUnit, settings.bighaSqFt) +
                ", perimeter " + Units.formatDistance(s.shape.lengthM, settings.distanceUnit)
            ShapeType.DISTANCE -> " — " + Units.formatDistance(s.shape.lengthM, settings.distanceUnit)
            ShapeType.POINT -> ""
        }
        "${s.name}$measure\nhttps://maps.google.com/?q=${f(c.lat, 7)},${f(c.lng, 7)}"
    }

    fun gpx(shapes: List<ExportShape>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"FieldMate\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        shapes.filter { it.type == ShapeType.POINT }.forEach { s ->
            val p = s.points[0]
            append("<wpt lat=\"${coord(p.lat)}\" lon=\"${coord(p.lng)}\"><name>${xmlEscape(s.name)}</name>")
            if (s.shape.notes.isNotBlank()) append("<desc>${xmlEscape(s.shape.notes)}</desc>")
            append("</wpt>\n")
        }
        shapes.filter { it.type != ShapeType.POINT }.forEach { s ->
            append("<trk><name>${xmlEscape(s.name)}</name>")
            if (s.shape.notes.isNotBlank()) append("<desc>${xmlEscape(s.shape.notes)}</desc>")
            append("<type>${if (s.type == ShapeType.AREA) "field" else "distance"}</type><trkseg>\n")
            val pts = if (s.type == ShapeType.AREA) s.closedRing else s.points
            pts.forEach { append("<trkpt lat=\"${coord(it.lat)}\" lon=\"${coord(it.lng)}\"/>\n") }
            append("</trkseg></trk>\n")
        }
        append("</gpx>\n")
    }

    /**
     * AutoCAD R12 DXF in UTM metres (WGS84). All shapes use the UTM zone of the first shape so
     * they line up; each folder becomes a layer and each shape gets a name label.
     */
    fun dxf(shapes: List<ExportShape>): String {
        val first = shapes.firstOrNull { it.points.isNotEmpty() }?.center ?: LatLng(0.0, 0.0)
        val zone = Utm.zoneFor(first.lng)
        val north = first.lat >= 0
        fun layer(s: ExportShape) = (s.folder ?: "FIELDS").uppercase().replace(Regex("[^A-Z0-9_-]"), "_").take(31).ifEmpty { "FIELDS" }
        fun en(p: LatLng): Pair<Double, Double> {
            val u = Utm.toUtm(p, zone)
            return u.easting to (if (north == u.north) u.northing else if (north) u.northing - 10_000_000 else u.northing + 10_000_000)
        }
        val sb = StringBuilder()
        fun g(code: Int, value: Any) { sb.append(code).append('\n').append(value).append('\n') }
        g(999, "FieldMate export. Coordinates: WGS84 / UTM zone $zone${if (north) "N" else "S"}, metres")
        g(0, "SECTION"); g(2, "HEADER")
        g(9, "\$INSUNITS"); g(70, 6)
        g(0, "ENDSEC")
        g(0, "SECTION"); g(2, "ENTITIES")
        for (s in shapes) {
            if (s.points.isEmpty()) continue
            val ly = layer(s)
            when (s.type) {
                ShapeType.POINT -> {
                    val (x, y) = en(s.points[0])
                    g(0, "POINT"); g(8, ly); g(10, f(x, 3)); g(20, f(y, 3)); g(30, "0.0")
                }
                else -> {
                    g(0, "POLYLINE"); g(8, ly); g(66, 1); g(70, if (s.type == ShapeType.AREA) 1 else 0)
                    g(10, "0.0"); g(20, "0.0"); g(30, "0.0")
                    s.points.forEach { p ->
                        val (x, y) = en(p)
                        g(0, "VERTEX"); g(8, ly); g(10, f(x, 3)); g(20, f(y, 3)); g(30, "0.0")
                    }
                    g(0, "SEQEND"); g(8, ly)
                }
            }
            val (cx, cy) = en(s.center)
            val label = s.name.replace("\n", " ") + if (s.type == ShapeType.AREA) " (" + f(s.shape.areaSqM / 10000, 4) + " ha)" else ""
            g(0, "TEXT"); g(8, ly); g(10, f(cx, 3)); g(20, f(cy, 3)); g(30, "0.0"); g(40, "3.0"); g(1, label); g(72, 1); g(11, f(cx, 3)); g(21, f(cy, 3)); g(31, "0.0")
        }
        g(0, "ENDSEC"); g(0, "EOF")
        return sb.toString()
    }
}
