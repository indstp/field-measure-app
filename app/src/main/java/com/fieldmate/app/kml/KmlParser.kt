package com.fieldmate.app.kml

import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.formats.ParsedShape
import com.fieldmate.app.geo.LatLng
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream


/** Reads Placemarks (Polygon, LineString, Point, including inside MultiGeometry) from KML. */
object KmlParser {

    fun parse(input: InputStream): List<ParsedShape> {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(input, null)

        val result = mutableListOf<ParsedShape>()
        val stack = ArrayList<String>()
        val folderNames = ArrayList<String?>()

        var inPlacemark = false
        var pmName = ""
        var pmDesc = ""
        var pmColor: Int? = null
        var pmTags = ""
        val pmData = HashMap<String, String>()
        var dataName: String? = null
        val geometries = mutableListOf<Pair<ShapeType, List<LatLng>>>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = localName(parser.name)
                    stack.add(tag)
                    when (tag) {
                        "Folder" -> folderNames.add(null)
                        "Placemark" -> {
                            inPlacemark = true
                            pmName = ""; pmDesc = ""; pmColor = null; pmTags = ""; pmData.clear()
                            geometries.clear()
                        }
                        "Data" -> dataName = parser.getAttributeValue(null, "name")
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val text = parser.text ?: ""
                    val tag = stack.lastOrNull()
                    val parent = stack.getOrNull(stack.size - 2)
                    when {
                        tag == "name" && parent == "Placemark" -> pmName += text
                        tag == "name" && parent == "Folder" && folderNames.isNotEmpty() ->
                            folderNames[folderNames.size - 1] = (folderNames.last() ?: "") + text
                        tag == "description" && parent == "Placemark" -> pmDesc += text
                        tag == "color" && inPlacemark && parent == "LineStyle" ->
                            pmColor = KmlWriter.parseKmlColor(text) ?: pmColor
                        tag == "value" && parent == "Data" && dataName == "tags" -> pmTags += text
                        tag == "value" && parent == "Data" && dataName in listOf("owner", "crop", "survey_no") ->
                            pmData[dataName!!] = (pmData[dataName!!] ?: "") + text
                        tag == "coordinates" && inPlacemark -> {
                            val pts = PointCodec.decode(text)
                            val type = when {
                                stack.contains("Polygon") && stack.contains("innerBoundaryIs") -> null
                                stack.contains("Polygon") -> ShapeType.AREA
                                stack.contains("LineString") || stack.contains("LinearRing") -> ShapeType.DISTANCE
                                stack.contains("Point") -> ShapeType.POINT
                                else -> null
                            }
                            if (type != null && pts.isNotEmpty()) {
                                val cleaned = if (type == ShapeType.AREA && pts.size > 3 && pts.first() == pts.last()) {
                                    pts.dropLast(1)
                                } else pts
                                geometries.add(type to cleaned)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localName(parser.name)
                    when (tag) {
                        "Placemark" -> {
                            inPlacemark = false
                            val folder = folderNames.lastOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                            val base = pmName.trim().ifEmpty { "Imported shape" }
                            geometries.forEachIndexed { i, (type, pts) ->
                                result.add(
                                    ParsedShape(
                                        name = if (geometries.size > 1) "$base (${i + 1})" else base,
                                        description = pmDesc.trim(),
                                        type = type,
                                        points = pts,
                                        folderName = folder,
                                        color = pmColor,
                                        tags = pmTags.trim(),
                                        owner = pmData["owner"]?.trim().orEmpty(),
                                        crop = pmData["crop"]?.trim().orEmpty(),
                                        surveyNo = pmData["survey_no"]?.trim().orEmpty(),
                                    )
                                )
                            }
                        }
                        "Folder" -> if (folderNames.isNotEmpty()) folderNames.removeAt(folderNames.size - 1)
                        "Data" -> dataName = null
                    }
                    if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun localName(name: String): String = name.substringAfter(':')
}
