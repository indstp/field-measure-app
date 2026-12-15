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
        assertEquals(1.0, Units.convertArea(AreaUnit.GUNTHA.sqM!! * 40, AreaUnit.ACRE, 27000.0), 1e-6)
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

    @Test
    fun valueGrowth() {
        val day = 24L * 3600 * 1000
        fun e(id: Long, shape: Long, d: Long, rate: Double) = com.fieldmate.app.data.LandValueEntity(
            id = id, shapeId = shape, date = d * day, rate = rate, rateUnit = "HECTARE", currency = "₹",
        )
        val list = listOf(e(1, 1, 0, 100.0), e(2, 1, 730, 121.0))
        val s = com.fieldmate.app.geo.ValueMath.summary(list, 20000.0, 27000.0)!!
        assertEquals(200.0, s.first, 1e-9)
        assertEquals(242.0, s.latest, 1e-9)
        assertEquals(0.21, s.changePct!!, 1e-9)
        assertEquals(0.10, s.perYear!!, 0.001)
        val p = com.fieldmate.app.geo.ValueMath.portfolio(list + e(3, 2, 365, 50.0), { 10000.0 }, 27000.0)
        assertEquals(listOf(100.0, 150.0, 171.0), p.map { it.second })
    }

    @Test
    fun currencyConversion() {
        val rates = com.fieldmate.app.data.Rates(mapOf("USD" to 1.0, "INR" to 80.0, "EUR" to 0.5), 0L)
        assertEquals(1.0, rates.convert(80.0, "INR", "USD")!!, 1e-9)
        assertEquals(50.0, rates.convert(8000.0, "INR", "EUR")!!, 1e-9)
        assertEquals(null, rates.convert(1.0, "XYZ", "USD"))
        val e = com.fieldmate.app.data.LandValueEntity(
            id = 1, shapeId = 1, date = 0, rate = 8000.0, rateUnit = "HECTARE", currency = "₹",
            kind = "MARKET", note = "",
        )
        assertEquals("INR", com.fieldmate.app.geo.Money.codeFor("₹"))
        assertEquals(100.0, rates.rateIn("USD")(e), 1e-9)
        assertTrue(rates.needsConversion(listOf(e), "USD"))
        // One hectare at 8000 INR/ha = 100 USD
        assertEquals(100.0, com.fieldmate.app.geo.ValueMath.total(e, 10_000.0, 27_225.0, rates.rateIn("USD")), 1e-6)
    }
}
