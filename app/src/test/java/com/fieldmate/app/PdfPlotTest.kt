package com.fieldmate.app

import com.fieldmate.app.formats.PdfPlotReader
import com.fieldmate.app.formats.Readers
import com.fieldmate.app.geo.Utm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater

/**
 * Reads small map PDFs made here, laid out like the village maps ArcMap exports: two surveys on their own
 * layers, numbers drawn digit by digit, and corner coordinates rounded to 5 decimals. Scale 1:1500.
 */
class PdfPlotTest {
    private val metresPerPoint = 1500 * 0.0254 / 72

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater().apply { setInput(data); finish() }
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!d.finished()) out.write(buffer, 0, d.deflate(buffer))
        return out.toByteArray()
    }

    private fun square(x: Int, y: Int, w: Int, h: Int) = "$x $y m $x ${y + h} l ${x + w} ${y + h} l ${x + w} $y l $x $y l S\n"

    /** Digits drawn one by one, each moved right by the width of the one before. */
    private fun label(text: String, x: Int, y: Int) =
        "BT /F1 1 Tf 3 0 0 3 $x $y Tm (${text[0]})Tj " + text.drop(1).map { "0.55 0 Td ($it)Tj " }.joinToString("") + "ET\n"

    private val content = "/OC /R BDC 1 0 0 RG\n" + square(100, 100, 100, 100) + square(200, 100, 200, 100) + "EMC\n" +
        "/OC /B BDC 0 0.44 1 RG\n" + square(100, 100, 50, 100) + square(150, 100, 100, 100) + square(250, 100, 150, 100) + "EMC\n" +
        "/OC /RL BDC 1 0 0 rg\n" + label("51", 120, 120) + label("7", 300, 120) + "EMC\n" +
        "/OC /BL BDC 0 g\n" + label("510", 110, 180) + label("8", 180, 180) + label("51", 350, 180) + "EMC\n" +
        "0 0 0 RG 10 10 m 10 790 l 590 790 l 590 10 l h S\n"

    /** Latitude and longitude of the page frame's corners in the order bottom left, top left, top right, bottom right. */
    private val corners: List<Double> = listOf(10 to 10, 10 to 790, 590 to 790, 590 to 10).flatMap { (x, y) ->
        val p = Utm.toLatLng(402000 + x * metresPerPoint, 2852000 + y * metresPerPoint, 45, true)
        listOf(p.lat, p.lng)
    }

    private fun pdf(
        content: String = this.content,
        measure: String = "/VP [<</BBox [10 790 590 10] /Measure 9 0 R>>]",
        lpts: String = "0 1 0 0 1 0 1 1",
        extra: String = "",
        packed: Boolean = false,
    ): ByteArray {
        val gpts = corners.joinToString(" ") { String.format(Locale.US, "%.5f", it) }
        val small = linkedMapOf(
            1 to "<</Type /Catalog /Pages 2 0 R>>",
            2 to "<</Type /Pages /Kids [3 0 R] /Count 1 /Resources <</Font <</F1 5 0 R>> /Properties <</R 6 0 R /B 7 0 R /RL 8 0 R /BL 10 0 R>> /XObject <</X 12 0 R>>>>>>",
            3 to "<</Type /Page /Parent 2 0 R /MediaBox [0 0 600 800] /Contents 4 0 R $measure>>",
            5 to "<</Type /Font /Subtype /TrueType /BaseFont /Arial /FirstChar 48 /Widths [556 556 556 556 556 556 556 556 556 556]>>",
            6 to "<</Type /OCG /Name (Old)>>", 7 to "<</Type /OCG /Name (New)>>",
            8 to "<</Type /OCG /Name (Old labels)>>", 10 to "<</Type /OCG /Name (New labels)>>",
            9 to "<</Type /Measure /Subtype /GEO /GPTS [$gpts] /LPTS [$lpts]>>",
        )
        val out = ByteArrayOutputStream()
        fun text(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        fun stream(n: Int, dict: String, body: ByteArray) {
            val data = deflate(body)
            text("$n 0 obj\n<<$dict /Filter /FlateDecode /Length ${data.size}>>\nstream\n"); out.write(data); text("\nendstream\nendobj\n")
        }
        text("%PDF-1.6\n")
        if (packed) {
            // PDF 1.5 and later may keep small objects together in one compressed stream.
            val header = StringBuilder(); val body = StringBuilder()
            small.forEach { (n, s) -> header.append("$n ${body.length} "); body.append(s).append('\n') }
            stream(20, "/Type /ObjStm /N ${small.size} /First ${header.length}", (header.toString() + body).toByteArray())
        } else small.forEach { (n, s) -> text("$n 0 obj\n$s\nendobj\n") }
        stream(4, "", content.toByteArray())
        stream(12, "/Type /XObject /Subtype /Form /BBox [0 0 600 800] /Matrix [1 0 0 1 0 0]", this.content.toByteArray())
        text("trailer\n<</Root 1 0 R $extra>>\n%%EOF")
        return out.toByteArray()
    }

    private fun squareMetres(points: Int) = points * metresPerPoint * metresPerPoint

    private fun checkMap(bytes: ByteArray) {
        val map = PdfPlotReader.read(bytes)
        assertEquals(listOf(2, 3), map.sets.map { it.count }.sorted())
        val both = map.find("51")
        assertEquals("both surveys have a plot 51, and 510 is not one of them", 2, both.size)
        val red = both.single { map.sets[it.set].color == 0xFFFF0000.toInt() }
        val blue = both.single { it !== red }
        assertEquals(squareMetres(100 * 100), red.area, red.area * 0.003)
        assertEquals(squareMetres(150 * 100), blue.area, blue.area * 0.003)
        assertEquals(400 * metresPerPoint, red.perimeter, 0.5)
        val expected = Utm.toLatLng(402000 + 100 * metresPerPoint, 2852000 + 100 * metresPerPoint, 45, true)
        assertTrue(red.points.any { com.fieldmate.app.geo.Geo.distance(it, expected) < 1.5 })
        // Only one set, and touching the map.
        assertEquals(listOf(blue), map.find("51", blue.set))
        assertEquals(setOf("7", "51"), map.at(380.0, 150.0).map { it.number }.toSet())
        assertTrue(map.at(20.0, 700.0).isEmpty())
    }

    @Test fun findsPlotsByNumberAndMeasuresThem() = checkMap(pdf())

    @Test fun readsPackedObjects() = checkMap(pdf(packed = true))

    @Test fun readsMapsDrawnInsideAForm() = checkMap(pdf(content = "q 1 0 0 1 0 0 cm /X Do Q"))

    @Test fun acceptsCornersCountedFromTheBottom() =
        checkMap(pdf(measure = "/VP [<</BBox [10 10 590 790] /Measure 9 0 R>>]", lpts = "0 0 0 1 1 1 1 0"))

    @Test fun searchIsForgiving() {
        val map = PdfPlotReader.read(pdf())
        assertEquals("Hindi digits", map.find("51"), map.find("५१"))
        assertEquals("starts of numbers when nothing matches exactly", listOf("51", "51", "510"), map.find("5").map { it.number!! }.sorted())
        assertTrue(map.find("99").isEmpty())
        assertTrue(map.find(" ").isEmpty())
    }

    private fun message(bytes: ByteArray): String? {
        try { PdfPlotReader.read(bytes) } catch (e: Readers.UnsupportedFile) { return e.message }
        fail("expected a message")
        return null
    }

    @Test fun explainsWhatItCannotRead() {
        assertEquals(PdfPlotReader.NO_LOCATION, message(pdf(measure = "")))
        assertEquals(PdfPlotReader.NO_PLOTS, message(pdf(content = "q 600 0 0 800 0 0 cm /Im1 Do Q")))
        assertEquals(PdfPlotReader.LOCKED, message(pdf(extra = "/Encrypt 30 0 R")))
        assertEquals(PdfPlotReader.NO_LOCATION, message("%PDF-1.4\nnothing here".toByteArray()))
    }

    @Test fun recognisesPdfFiles() {
        assertTrue(PdfPlotReader.isPdf(pdf()))
        assertTrue(!PdfPlotReader.isPdf("<kml></kml>".toByteArray()))
    }
}
