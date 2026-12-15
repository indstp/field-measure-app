package com.fieldmate.app.formats

import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Utm
import com.fieldmate.app.kml.KmlParser
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

/** Reads shapes from KML, KMZ, GeoJSON, GPX, zipped Shapefiles, CSV and WKT files. */
object Readers {

    class UnsupportedFile(message: String) : Exception(message)

    fun read(fileName: String, bytes: ByteArray): List<ParsedShape> {
        val lower = fileName.lowercase()
        if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) return readZip(bytes, fileName)
        if (lower.endsWith(".shp")) throw UnsupportedFile("Please share the whole shapefile as a .zip (with .shp, .dbf and .prj files)")
        val text = bytes.toString(Charsets.UTF_8).removePrefix("﻿")
        val head = text.take(2000).trimStart()
        return when {
            lower.endsWith(".geojson") || lower.endsWith(".json") || head.startsWith("{") -> geoJson(text)
            lower.endsWith(".gpx") || head.contains("<gpx") -> gpx(bytes)
            lower.endsWith(".kml") || head.contains("<kml") || head.contains("<Placemark") || head.contains("<Document") ->
                KmlParser.parse(ByteArrayInputStream(bytes))
            lower.endsWith(".wkt") || Regex("^(POLYGON|MULTIPOLYGON|LINESTRING|MULTILINESTRING|POINT|MULTIPOINT)", RegexOption.IGNORE_CASE).containsMatchIn(head) ->
                text.lines().filter { it.isNotBlank() }.flatMapIndexed { i, line -> wkt(line).map { (t, p) -> shape("Shape ${i + 1}", t, p) } }
            lower.endsWith(".csv") || lower.endsWith(".txt") || head.contains(",") -> csv(text)
            else -> throw UnsupportedFile("This file type is not supported")
        }
    }

    private fun shape(name: String, type: ShapeType, pts: List<LatLng>, desc: String = "", folder: String? = null, tags: String = "", color: Int? = null) =
        ParsedShape(name.trim().ifEmpty { "Imported shape" }, desc, type, pts, folder?.trim()?.ifEmpty { null }, color, tags)

    private fun ringToArea(pts: List<LatLng>): List<LatLng> =
        if (pts.size > 3 && pts.first() == pts.last()) pts.dropLast(1) else pts

    // ---------------- ZIP (KMZ / zipped shapefile / zipped anything) ----------------

    private fun readZip(bytes: ByteArray, fileName: String): List<ParsedShape> {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            var total = 0L
            while (e != null) {
                if (!e.isDirectory) {
                    val data = zip.readBytes()
                    total += data.size
                    if (total > 200L * 1024 * 1024) throw UnsupportedFile("ZIP file is too large")
                    entries[e.name] = data
                }
                e = zip.nextEntry
            }
        }
        val result = mutableListOf<ParsedShape>()
        val shps = entries.keys.filter { it.lowercase().endsWith(".shp") }
        for (shp in shps) {
            val base = shp.dropLast(4)
            fun sibling(ext: String) = entries.entries.firstOrNull { it.key.equals("$base.$ext", ignoreCase = true) }?.value
            result += shapefile(entries[shp]!!, sibling("dbf"), sibling("prj")?.toString(Charsets.UTF_8), base.substringAfterLast('/'))
        }
        for ((name, data) in entries) {
            val l = name.lowercase()
            if (l.endsWith(".kml") || l.endsWith(".geojson") || l.endsWith(".json") || l.endsWith(".gpx") || l.endsWith(".csv") || l.endsWith(".wkt")) {
                runCatching { result += read(name, data) }
            }
        }
        if (result.isEmpty()) throw UnsupportedFile("No shapes found inside $fileName")
        return result
    }

    // ---------------- GeoJSON ----------------

    private fun geoJson(text: String): List<ParsedShape> {
        val root = JSONObject(text)
        val out = mutableListOf<ParsedShape>()
        fun pos(a: JSONArray) = LatLng(a.getDouble(1), a.getDouble(0))
        fun line(a: JSONArray) = (0 until a.length()).map { pos(a.getJSONArray(it)) }
        fun geometries(g: JSONObject?): List<Pair<ShapeType, List<LatLng>>> {
            if (g == null) return emptyList()
            val c = g.optJSONArray("coordinates")
            return when (g.optString("type")) {
                "Point" -> listOf(ShapeType.POINT to listOf(pos(c!!)))
                "MultiPoint" -> (0 until c!!.length()).map { ShapeType.POINT to listOf(pos(c.getJSONArray(it))) }
                "LineString" -> listOf(ShapeType.DISTANCE to line(c!!))
                "MultiLineString" -> (0 until c!!.length()).map { ShapeType.DISTANCE to line(c.getJSONArray(it)) }
                "Polygon" -> listOf(ShapeType.AREA to ringToArea(line(c!!.getJSONArray(0))))
                "MultiPolygon" -> (0 until c!!.length()).map { ShapeType.AREA to ringToArea(line(c.getJSONArray(it).getJSONArray(0))) }
                "GeometryCollection" -> g.optJSONArray("geometries")?.let { arr -> (0 until arr.length()).flatMap { geometries(arr.getJSONObject(it)) } } ?: emptyList()
                else -> emptyList()
            }
        }
        fun prop(p: JSONObject?, vararg keys: String): String {
            if (p == null) return ""
            for (k in keys) {
                val v = p.opt(k) ?: p.keys().asSequence().firstOrNull { it.equals(k, ignoreCase = true) }?.let { p.opt(it) }
                if (v != null && v != JSONObject.NULL && v.toString().isNotBlank()) return v.toString()
            }
            return ""
        }
        fun feature(f: JSONObject, index: Int) {
            val p = f.optJSONObject("properties")
            val name = prop(p, "name", "title", "label", "id").ifEmpty { "Shape ${index + 1}" }
            val colorText = prop(p, "color", "stroke", "fill")
            val color = runCatching { android.graphics.Color.parseColor(colorText) }.getOrNull()
            val geoms = geometries(f.optJSONObject("geometry"))
            geoms.forEachIndexed { i, (t, pts) ->
                if (pts.isNotEmpty()) out += shape(
                    if (geoms.size > 1) "$name (${i + 1})" else name, t, pts,
                    desc = prop(p, "description", "desc", "notes"),
                    folder = prop(p, "folder", "group"),
                    tags = prop(p, "tags"),
                    color = color,
                )
            }
        }
        when (root.optString("type")) {
            "FeatureCollection" -> root.getJSONArray("features").let { arr -> (0 until arr.length()).forEach { feature(arr.getJSONObject(it), it) } }
            "Feature" -> feature(root, 0)
            else -> geometries(root).forEachIndexed { i, (t, p) -> out += shape("Shape ${i + 1}", t, p) }
        }
        return out
    }

    // ---------------- GPX ----------------

    private fun gpx(bytes: ByteArray): List<ParsedShape> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), null)
        val out = mutableListOf<ParsedShape>()
        var current: String? = null // wpt, trk, rte
        var name = ""; var desc = ""; var kind = ""
        val pts = mutableListOf<LatLng>()
        val segments = mutableListOf<List<LatLng>>()
        val stack = ArrayList<String>()
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    stack += tag
                    when (tag) {
                        "wpt", "trk", "rte" -> if (current == null) {
                            current = tag; name = ""; desc = ""; kind = ""; pts.clear(); segments.clear()
                            if (tag == "wpt") pts += LatLng(parser.getAttributeValue(null, "lat").toDouble(), parser.getAttributeValue(null, "lon").toDouble())
                        }
                        "trkpt", "rtept" -> pts += LatLng(parser.getAttributeValue(null, "lat").toDouble(), parser.getAttributeValue(null, "lon").toDouble())
                    }
                }
                XmlPullParser.TEXT -> {
                    val parent = stack.getOrNull(stack.size - 2)
                    if (parent == current) when (stack.lastOrNull()) {
                        "name" -> name += parser.text
                        "desc" -> desc += parser.text
                        "type" -> kind += parser.text
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    if (tag == "trkseg") { segments += pts.toList(); pts.clear() }
                    if (tag == current) {
                        if (tag == "trk" && pts.isNotEmpty()) { segments += pts.toList(); pts.clear() }
                        when (tag) {
                            "wpt" -> out += shape(name.ifBlank { "Waypoint" }, ShapeType.POINT, pts.toList(), desc)
                            "rte" -> if (pts.size >= 2) out += shape(name.ifBlank { "Route" }, ShapeType.DISTANCE, pts.toList(), desc)
                            "trk" -> segments.filter { it.size >= 2 }.forEachIndexed { i, seg ->
                                val closed = seg.size > 3 && seg.first() == seg.last()
                                val isArea = kind.trim().equals("field", ignoreCase = true) || closed
                                val n = name.ifBlank { "Track" }
                                out += shape(
                                    if (segments.size > 1) "$n (${i + 1})" else n,
                                    if (isArea) ShapeType.AREA else ShapeType.DISTANCE,
                                    if (isArea) ringToArea(seg) else seg, desc,
                                )
                            }
                        }
                        current = null
                    }
                    if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                }
            }
            ev = parser.next()
        }
        return out
    }

    // ---------------- WKT ----------------

    /** Parses one WKT geometry. Polygons use their outer ring. */
    fun wkt(text: String): List<Pair<ShapeType, List<LatLng>>> {
        val t = text.trim()
        val type = t.substringBefore('(').trim().uppercase().removeSuffix(" Z").removeSuffix(" M").removeSuffix(" ZM").trim()
        val body = t.substringAfter('(', "").substringBeforeLast(')', "")
        fun coords(s: String) = s.replace("(", " ").replace(")", " ").split(",").mapNotNull { pair ->
            val n = pair.trim().split(Regex("\\s+")).mapNotNull { it.toDoubleOrNull() }
            if (n.size >= 2) LatLng(n[1], n[0]) else null
        }
        fun groups(s: String): List<String> = Regex("\\(([^()]*)\\)").findAll(s).map { it.groupValues[1] }.toList()
        return when (type) {
            "POINT" -> listOf(ShapeType.POINT to coords(body).take(1))
            "MULTIPOINT" -> coords(body).map { ShapeType.POINT to listOf(it) }
            "LINESTRING" -> listOf(ShapeType.DISTANCE to coords(body))
            "MULTILINESTRING" -> groups(body).map { ShapeType.DISTANCE to coords(it) }
            "POLYGON" -> groups(body).take(1).map { ShapeType.AREA to ringToArea(coords(it)) }
            "MULTIPOLYGON" -> Regex("\\(\\s*\\(([^()]*)\\)").findAll(body).map { ShapeType.AREA to ringToArea(coords(it.groupValues[1])) }.toList()
            else -> emptyList()
        }.filter { it.second.isNotEmpty() }
    }

    // ---------------- CSV ----------------

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        val sep = if (!line.contains(',') && line.contains(';')) ';' else if (!line.contains(',') && line.contains('\t')) '\t' else ','
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == sep && !quoted -> { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString()
        return out.map { it.trim() }
    }

    /**
     * CSV with a WKT column (one shape per row), or with latitude/longitude columns
     * (rows with the same name form one shape; a single row is a marker).
     */
    private fun csv(text: String): List<ParsedShape> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.size < 2) throw UnsupportedFile("The CSV file has no data rows")
        val header = parseCsvLine(lines[0]).map { it.lowercase() }
        fun idx(vararg names: String) = header.indexOfFirst { h -> names.any { h == it } }
        val iName = idx("name", "shape_name", "title", "field")
        val iWkt = idx("wkt", "geometry", "geom", "the_geom")
        val iLat = idx("latitude", "lat", "y")
        val iLng = idx("longitude", "lon", "lng", "long", "x")
        val iFolder = idx("folder", "group")
        val iTags = idx("tags")
        val iNotes = idx("notes", "description", "desc")
        val iType = idx("type")
        val rows = lines.drop(1).map { parseCsvLine(it) }
        fun cell(r: List<String>, i: Int) = if (i >= 0 && i < r.size) r[i] else ""
        if (iWkt >= 0) {
            return rows.flatMapIndexed { n, r ->
                wkt(cell(r, iWkt)).map { (t, p) ->
                    shape(cell(r, iName).ifEmpty { "Shape ${n + 1}" }, t, p, cell(r, iNotes), cell(r, iFolder), cell(r, iTags))
                }
            }
        }
        if (iLat < 0 || iLng < 0) throw UnsupportedFile("The CSV needs a WKT column or latitude and longitude columns")
        val groups = LinkedHashMap<String, MutableList<List<String>>>()
        rows.forEachIndexed { n, r ->
            val key = if (iName >= 0) cell(r, iName) else "Imported points"
            groups.getOrPut(key.ifEmpty { "Point ${n + 1}" }) { mutableListOf() } += r
        }
        return groups.map { (name, rs) ->
            val pts = rs.mapNotNull { r ->
                val lat = cell(r, iLat).toDoubleOrNull(); val lng = cell(r, iLng).toDoubleOrNull()
                if (lat != null && lng != null) LatLng(lat, lng) else null
            }
            val typeText = cell(rs[0], iType).lowercase()
            val type = when {
                pts.size == 1 -> ShapeType.POINT
                typeText.startsWith("dist") || typeText.startsWith("line") -> ShapeType.DISTANCE
                pts.size == 2 -> ShapeType.DISTANCE
                else -> ShapeType.AREA
            }
            shape(name, type, if (type == ShapeType.AREA) ringToArea(pts) else pts, cell(rs[0], iNotes), cell(rs[0], iFolder), cell(rs[0], iTags))
        }.filter { it.points.isNotEmpty() }
    }

    // ---------------- Shapefile ----------------

    private fun dbfRecords(bytes: ByteArray?): List<Map<String, String>> {
        if (bytes == null || bytes.size < 32) return emptyList()
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val count = b.getInt(4)
        val headerLen = b.getShort(8).toInt() and 0xFFFF
        val recordLen = b.getShort(10).toInt() and 0xFFFF
        val fields = mutableListOf<Pair<String, Int>>()
        var pos = 32
        while (pos + 32 <= headerLen && bytes[pos] != 0x0D.toByte()) {
            val name = String(bytes, pos, 11, Charsets.US_ASCII).trimEnd('\u0000', ' ')
            fields += name to (bytes[pos + 16].toInt() and 0xFF)
            pos += 32
        }
        return (0 until count).mapNotNull { r ->
            val start = headerLen + r * recordLen
            if (start + recordLen > bytes.size) return@mapNotNull null
            var off = start + 1
            fields.associate { (name, len) ->
                val v = String(bytes, off, len, Charsets.UTF_8).trim()
                off += len
                name.uppercase() to v
            }
        }
    }

    private fun shapefile(shp: ByteArray, dbf: ByteArray?, prj: String?, baseName: String): List<ParsedShape> {
        val records = dbfRecords(dbf)
        val utmZone = prj?.let { Regex("UTM[_ ]zone[_ ](\\d{1,2})([NS]?)", RegexOption.IGNORE_CASE).find(it) }
        val projected = prj?.contains("PROJCS") == true
        if (projected && utmZone == null) throw UnsupportedFile("$baseName uses a map projection FieldMate can't read yet. Please save it in WGS84 (latitude/longitude) or UTM.")
        val zone = utmZone?.groupValues?.get(1)?.toInt()
        val north = utmZone?.groupValues?.get(2)?.uppercase() != "S"
        fun toLatLng(x: Double, y: Double): LatLng = if (zone != null) Utm.toLatLng(x, y, zone, north) else LatLng(y, x)

        val b = ByteBuffer.wrap(shp)
        val out = mutableListOf<ParsedShape>()
        var pos = 100
        var index = 0
        while (pos + 8 <= shp.size) {
            b.order(ByteOrder.BIG_ENDIAN)
            val contentLen = b.getInt(pos + 4) * 2
            val start = pos + 8
            if (start + contentLen > shp.size || contentLen < 4) break
            b.order(ByteOrder.LITTLE_ENDIAN)
            val type = b.getInt(start)
            val attrs = records.getOrNull(index) ?: emptyMap()
            val name = listOf("NAME", "TITLE", "LABEL", "FIELD", "ID").firstNotNullOfOrNull { k -> attrs[k]?.takeIf { it.isNotBlank() } }
                ?: attrs.values.firstOrNull { it.isNotBlank() && it.toDoubleOrNull() == null } ?: "$baseName ${index + 1}"
            val folder = attrs["FOLDER"]?.takeIf { it.isNotBlank() }
            val tags = attrs["TAGS"] ?: ""
            val notes = attrs["NOTES"] ?: ""
            when (type) {
                1, 11, 21 -> out += shape(name, ShapeType.POINT, listOf(toLatLng(b.getDouble(start + 4), b.getDouble(start + 12))), notes, folder, tags)
                8, 18, 28 -> {
                    val n = b.getInt(start + 36)
                    (0 until n).forEach { i -> out += shape("$name (${i + 1})", ShapeType.POINT, listOf(toLatLng(b.getDouble(start + 40 + 16 * i), b.getDouble(start + 48 + 16 * i))), notes, folder, tags) }
                }
                3, 13, 23, 5, 15, 25 -> {
                    val numParts = b.getInt(start + 36)
                    val numPoints = b.getInt(start + 40)
                    val parts = (0 until numParts).map { b.getInt(start + 44 + 4 * it) }
                    val ptsStart = start + 44 + 4 * numParts
                    val all = (0 until numPoints).map { i -> toLatLng(b.getDouble(ptsStart + 16 * i), b.getDouble(ptsStart + 16 * i + 8)) }
                    val rings = parts.mapIndexed { i, s -> all.subList(s, if (i + 1 < parts.size) parts[i + 1] else numPoints) }
                    val isPolygon = type % 10 == 5
                    val kept = if (isPolygon) {
                        // Outer rings are clockwise in shapefiles; holes are skipped.
                        rings.filter { r -> var a = 0.0; for (i in r.indices) { val p = r[i]; val q = r[(i + 1) % r.size]; a += p.lng * q.lat - q.lng * p.lat }; a <= 0 }
                            .ifEmpty { rings.take(1) }
                    } else rings
                    kept.forEachIndexed { i, r ->
                        out += shape(
                            if (kept.size > 1) "$name (${i + 1})" else name,
                            if (isPolygon) ShapeType.AREA else ShapeType.DISTANCE,
                            if (isPolygon) ringToArea(r) else r, notes, folder, tags,
                        )
                    }
                }
            }
            index++
            pos = start + contentLen
        }
        return out.filter { s -> s.points.isNotEmpty() && s.points.all { it.lat in -90.0..90.0 && it.lng in -180.0..180.0 } }
    }
}
