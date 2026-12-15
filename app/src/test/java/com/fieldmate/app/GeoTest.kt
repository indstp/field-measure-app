package com.fieldmate.app

import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Units
import com.fieldmate.app.kml.KmlWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoTest {
    // Roughly a 100 m x 100 m square near Delhi.
    private val square = listOf(
        LatLng(28.6000, 77.2000),
        LatLng(28.6000, 77.2010224),
        LatLng(28.6008993, 77.2010224),
        LatLng(28.6008993, 77.2000),
    )

    @Test
    fun areaOfSquareIsAboutOneHectare() {
        val a = Geo.area(square)
        assertEquals(10_000.0, a, 100.0)
        assertEquals(1.0, Units.convertArea(a, AreaUnit.HECTARE, 27000.0), 0.01)
        assertEquals(2.47, Units.convertArea(a, AreaUnit.ACRE, 27000.0), 0.03)
    }

    @Test
    fun perimeterOfSquareIsAbout400m() {
        assertEquals(400.0, Geo.perimeter(square), 2.0)
    }

    @Test
    fun pointCodecRoundTrip() {
        assertEquals(square, PointCodec.decode(PointCodec.encode(square)))
    }

    @Test
    fun kmlContainsClosedPolygonAndFolder() {
        val shape = ShapeEntity(
            id = 1, name = "Field <A>", type = ShapeType.AREA.name,
            points = PointCodec.encode(square), color = 0xFF2E7D32.toInt(), folderId = 5,
        )
        val kml = KmlWriter.write("Doc", listOf(shape), mapOf(5L to "Village"))
        assertTrue(kml.contains("<Folder>\n<name>Village</name>"))
        assertTrue(kml.contains("Field &lt;A&gt;"))
        assertTrue(kml.contains("<Polygon>"))
        assertEquals(0xFF2E7D32.toInt(), KmlWriter.parseKmlColor("ff327d2e"))
    }

    @Test
    fun worldUnitsConvert() {
        assertEquals(1.0, Units.convertArea(1600.0, AreaUnit.RAI, 27000.0), 1e-9)
        assertEquals(1.0, Units.convertArea(10000.0, AreaUnit.HECTARE, 27000.0), 1e-9)
        assertEquals(20.0, Units.convertArea(AreaUnit.KANAL.sqM!!, AreaUnit.MARLA, 27000.0), 1e-6)
        assertEquals(40.0, Units.convertArea(AreaUnit.GUNTHA.sqM!! * 40, AreaUnit.ACRE, 27000.0), 0.001 * 40)
        assertEquals(AreaUnit.HECTARE, Units.defaultAreaUnit("DE"))
        assertEquals(AreaUnit.ACRE, Units.defaultAreaUnit("in"))
    }

    @Test
    fun cornerPlacemarksSkipTakenCorners() {
        val shape = com.fieldmate.app.data.ShapeEntity(
            id = 7, name = "F", notes = "", type = "AREA",
            points = "77.0,28.0 77.001,28.0 77.001,28.001", color = 0, folderId = null,
            createdAt = 0, updatedAt = 0,
        )
        val taken = listOf(com.fieldmate.app.data.PlacemarkEntity(id = 1, shapeId = 7, name = "A", lat = 28.0, lng = 77.0, sortOrder = 1, cornerIndex = 0))
        val pms = com.fieldmate.app.formats.cornerPlacemarks(shape, taken)
        assertEquals(listOf("2", "3"), pms.map { it.name })
    }
}
