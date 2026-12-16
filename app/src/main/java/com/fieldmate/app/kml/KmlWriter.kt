package com.fieldmate.app.kml

import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import java.util.Locale

object KmlWriter {

    /**
     * Writes shapes into one KML document. Shapes are grouped into KML folders
     * named after their app folder, so the structure survives in Google Earth.
     */
    fun write(
        documentName: String,
        shapes: List<ShapeEntity>,
        folderNames: Map<Long, String>,
        /** Picture paths inside a KMZ, per shape id, shown in the placemark's balloon. */
        images: Map<Long, List<String>> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<kml xmlns="http://www.opengis.net/kml/2.2">""").append('\n')
        sb.append("<Document>\n")
        sb.append("<name>").append(esc(documentName)).append("</name>\n")

        val grouped = shapes.groupBy { it.folderId }
        grouped[null]?.forEach { appendPlacemark(sb, it, images[it.id].orEmpty()) }
        grouped.filterKeys { it != null }
            .toList()
            .sortedBy { (id, _) -> folderNames[id]?.lowercase() ?: "" }
            .forEach { (id, items) ->
                sb.append("<Folder>\n<name>").append(esc(folderNames[id] ?: "Folder")).append("</name>\n")
                items.forEach { appendPlacemark(sb, it, images[it.id].orEmpty()) }
                sb.append("</Folder>\n")
            }

        sb.append("</Document>\n</kml>\n")
        return sb.toString()
    }

    private fun appendPlacemark(sb: StringBuilder, shape: ShapeEntity, images: List<String> = emptyList()) {
        val points = shape.latLngs
        if (points.isEmpty()) return
        sb.append("<Placemark>\n")
        sb.append("<name>").append(esc(shape.name)).append("</name>\n")
        if (images.isNotEmpty()) {
            val html = buildString {
                if (shape.notes.isNotBlank()) append(esc(shape.notes).replace("\n", "<br/>")).append("<br/>")
                images.forEach { append("<img src=\"").append(it).append("\" width=\"480\"/><br/>") }
            }
            sb.append("<description><![CDATA[").append(html.replace("]]>", "]]&gt;")).append("]]></description>\n")
        } else if (shape.notes.isNotBlank()) {
            sb.append("<description>").append(esc(shape.notes)).append("</description>\n")
        }
        val line = kmlColor(shape.color, 0xFF)
        val fill = kmlColor(shape.color, 0x55)
        sb.append("<Style><LineStyle><color>").append(line).append("</color><width>3</width></LineStyle>")
        sb.append("<PolyStyle><color>").append(fill).append("</color></PolyStyle></Style>\n")

        sb.append("<ExtendedData>\n")
        data(sb, "area_sq_m", String.format(Locale.US, "%.2f", shape.areaSqM))
        data(sb, "length_m", String.format(Locale.US, "%.2f", shape.lengthM))
        if (shape.tags.isNotBlank()) data(sb, "tags", shape.tags)
        if (shape.owner.isNotBlank()) data(sb, "owner", shape.owner)
        if (shape.crop.isNotBlank()) data(sb, "crop", shape.crop)
        if (shape.surveyNo.isNotBlank()) data(sb, "survey_no", shape.surveyNo)
        if (shape.createdAt > 0) data(sb, "created", iso(shape.createdAt))
        if (shape.updatedAt > 0) data(sb, "updated", iso(shape.updatedAt))
        sb.append("</ExtendedData>\n")

        val coords = points.joinToString(" ") { String.format(Locale.US, "%.8f,%.8f,0", it.lng, it.lat) }
        when (shape.shapeType) {
            ShapeType.AREA -> {
                val closed = if (points.size > 1 && points.first() != points.last()) {
                    coords + String.format(Locale.US, " %.8f,%.8f,0", points.first().lng, points.first().lat)
                } else coords
                sb.append("<Polygon><outerBoundaryIs><LinearRing><coordinates>")
                    .append(closed)
                    .append("</coordinates></LinearRing></outerBoundaryIs></Polygon>\n")
            }
            ShapeType.DISTANCE -> sb.append("<LineString><coordinates>").append(coords).append("</coordinates></LineString>\n")
            ShapeType.POINT -> sb.append("<Point><coordinates>")
                .append(String.format(Locale.US, "%.8f,%.8f,0", points[0].lng, points[0].lat))
                .append("</coordinates></Point>\n")
        }
        sb.append("</Placemark>\n")
    }

    private fun data(sb: StringBuilder, name: String, value: String) {
        sb.append("<Data name=\"").append(esc(name)).append("\"><value>").append(esc(value)).append("</value></Data>\n")
    }

    /** KML colours are aabbggrr. */
    private fun kmlColor(argb: Int, alpha: Int): String {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return String.format(Locale.US, "%02x%02x%02x%02x", alpha, b, g, r)
    }

    /** Parses a KML aabbggrr colour into an opaque Android ARGB int. */
    fun parseKmlColor(text: String): Int? {
        val t = text.trim().removePrefix("#")
        if (t.length != 8) return null
        val v = t.toLongOrNull(16) ?: return null
        val b = ((v shr 16) and 0xFF).toInt()
        val g = ((v shr 8) and 0xFF).toInt()
        val r = (v and 0xFF).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun esc(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(c)
        }
    }

    private fun iso(ms: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(java.util.Date(ms))
}
