package com.fieldmate.app

import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.formats.BinaryWriters
import com.fieldmate.app.formats.ExportShape
import com.fieldmate.app.formats.Readers
import com.fieldmate.app.formats.TextWriters
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Utm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class FormatsTest {
    private val square = listOf(
        LatLng(28.6000, 77.2000), LatLng(28.6000, 77.2010224),
        LatLng(28.6008993, 77.2010224), LatLng(28.6008993, 77.2000),
    )
    private val field = ExportShape(
        ShapeEntity(id = 1, name = "Field, \"A\"", type = ShapeType.AREA.name, points = PointCodec.encode(square),
            color = 0xFF2E7D32.toInt(), areaSqM = 10000.0, lengthM = 400.0),
        "Village",
    )
    private val marker = ExportShape(
        ShapeEntity(id = 2, name = "Well", type = ShapeType.POINT.name, points = PointCodec.encode(square.take(1)), color = 0xFF1565C0.toInt()),
        null,
    )

    @Test
    fun utmRoundTrip() {
        val p = LatLng(28.6139, 77.2090)
        val u = Utm.toUtm(p)
        assertEquals(43, u.zone)
        val back = Utm.toLatLng(u.easting, u.northing, u.zone, u.north)
        assertEquals(p.lat, back.lat, 1e-6)
        assertEquals(p.lng, back.lng, 1e-6)
    }

    @Test
    fun wktRoundTrip() {
        val wkt = TextWriters.wkt(field)
        assertTrue(wkt.startsWith("POLYGON (("))
        val parsed = Readers.wkt(wkt)
        assertEquals(1, parsed.size)
        assertEquals(ShapeType.AREA, parsed[0].first)
        assertEquals(4, parsed[0].second.size)
    }

    @Test
    fun csvQuotesNames() {
        val csv = TextWriters.csv(listOf(field, marker))
        assertTrue(csv.contains("\"Field, \"\"A\"\"\""))
        assertEquals(3, csv.trim().lines().size)
    }

    @Test
    fun geoJsonHasFeatures() {
        val json = TextWriters.geoJson(listOf(field, marker))
        assertTrue(json.contains("\"Polygon\""))
        assertTrue(json.contains("\"Point\""))
        assertTrue(json.contains("\"folder\": \"Village\""))
    }

    private fun zipNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) { names += e.name; e = z.nextEntry }
        }
        return names
    }

    @Test
    fun shapefileZipHasAllParts() {
        val names = zipNames(BinaryWriters.shapefileZip(listOf(field, marker), "test"))
        listOf("shp", "shx", "dbf", "prj").forEach { ext ->
            assertTrue(names.contains("test_fields.$ext"))
            assertTrue(names.contains("test_markers.$ext"))
        }
    }

    @Test
    fun xlsxHasTwoSheets() {
        val names = zipNames(BinaryWriters.xlsx(listOf(field, marker)))
        assertTrue(names.contains("xl/worksheets/sheet1.xml"))
        assertTrue(names.contains("xl/worksheets/sheet2.xml"))
    }

    @Test
    fun dxfIsUtm() {
        val dxf = TextWriters.dxf(listOf(field))
        assertTrue(dxf.contains("UTM zone 43N"))
        assertTrue(dxf.trim().endsWith("EOF"))
    }
}
