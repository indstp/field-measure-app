package com.fieldmate.app.formats

import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.LatLng
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object BinaryWriters {

    // ---------------- Excel (.xlsx) ----------------

    private fun col(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.insert(0, ('A' + r)); n = (n - 1) / 26 }
        return sb.toString()
    }

    private fun sheetXml(header: List<String>, rows: List<List<Any>>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        append("<sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>")
        append("<sheetData>")
        (listOf<List<Any>>(header) + rows).forEachIndexed { r, row ->
            append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, v ->
                val ref = col(c) + (r + 1)
                when (v) {
                    is Number -> append("<c r=\"$ref\"><v>$v</v></c>")
                    else -> append("<c r=\"$ref\" t=\"inlineStr\"").append(if (r == 0) " s=\"1\"" else "")
                        .append("><is><t xml:space=\"preserve\">").append(xmlEscape(v.toString())).append("</t></is></c>")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    /** A real .xlsx workbook with a "Fields" sheet and a "Corners" sheet. */
    fun xlsx(shapes: List<ExportShape>): ByteArray {
        val sheets = listOf(
            "Fields" to sheetXml(TextWriters.summaryHeader, shapes.map { TextWriters.summaryRow(it) }),
            "Corners" to sheetXml(TextWriters.cornerHeader, shapes.flatMap { TextWriters.cornerRows(it) }),
        )
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
            }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                sheets.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } +
                "</Types>")
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                sheets.indices.joinToString("") { """<sheet name="${sheets[it].first}" sheetId="${it + 1}" r:id="rId${it + 1}"/>""" } +
                "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            put("xl/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="2"><xf fontId="0"/><xf fontId="1" applyFont="1"/></cellXfs></styleSheet>""")
            sheets.forEachIndexed { i, (_, xml) -> put("xl/worksheets/sheet${i + 1}.xml", xml) }
        }
        return out.toByteArray()
    }

    // ---------------- Esri Shapefile ----------------

    private const val PRJ_WGS84 = "GEOGCS[\"GCS_WGS_1984\",DATUM[\"D_WGS_1984\",SPHEROID[\"WGS_1984\",6378137.0,298.257223563]],PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]]"

    private class Field(val name: String, val type: Char, val length: Int, val decimals: Int = 0)

    private val dbfFields = listOf(
        Field("NAME", 'C', 100), Field("FOLDER", 'C', 60), Field("TAGS", 'C', 120),
        Field("AREA_M2", 'N', 16, 2), Field("AREA_HA", 'N', 14, 4), Field("AREA_AC", 'N', 14, 4),
        Field("LENGTH_M", 'N', 14, 2), Field("NOTES", 'C', 200),
    )

    private fun dbf(shapes: List<ExportShape>): ByteArray {
        val recordLen = 1 + dbfFields.sumOf { it.length }
        val headerLen = 32 + 32 * dbfFields.size + 1
        val buf = ByteBuffer.allocate(headerLen + recordLen * shapes.size + 1).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(3); buf.put(126); buf.put(1); buf.put(1)
        buf.putInt(shapes.size); buf.putShort(headerLen.toShort()); buf.putShort(recordLen.toShort())
        repeat(20) { buf.put(0) }
        for (f in dbfFields) {
            val nameBytes = f.name.toByteArray(Charsets.US_ASCII).copyOf(11)
            buf.put(nameBytes); buf.put(f.type.code.toByte()); buf.putInt(0)
            buf.put(f.length.toByte()); buf.put(f.decimals.toByte()); repeat(14) { buf.put(0) }
        }
        buf.put(0x0D)
        for (s in shapes) {
            buf.put(' '.code.toByte())
            val sh = s.shape
            val values = listOf(
                sh.name, s.folder ?: "", sh.tags,
                String.format(java.util.Locale.US, "%.2f", sh.areaSqM),
                String.format(java.util.Locale.US, "%.4f", sh.areaSqM / 10000),
                String.format(java.util.Locale.US, "%.4f", sh.areaSqM / 4046.8564224),
                String.format(java.util.Locale.US, "%.2f", sh.lengthM),
                sh.notes.replace('\n', ' '),
            )
            dbfFields.forEachIndexed { i, f ->
                val raw = values[i].toByteArray(Charsets.UTF_8)
                val bytes = ByteArray(f.length) { ' '.code.toByte() }
                if (f.type == 'N') {
                    val b = raw.copyOf(minOf(raw.size, f.length))
                    System.arraycopy(b, 0, bytes, f.length - b.size, b.size)
                } else {
                    // Cut on a character boundary so UTF-8 text is never broken.
                    var n = minOf(raw.size, f.length)
                    while (n > 0 && n < raw.size && (raw[n].toInt() and 0xC0) == 0x80) n--
                    System.arraycopy(raw, 0, bytes, 0, n)
                }
                buf.put(bytes)
            }
        }
        buf.put(0x1A)
        return buf.array()
    }

    /** Signed area in lon/lat; negative means clockwise. */
    private fun signedArea(r: List<LatLng>): Double {
        var a = 0.0
        for (i in r.indices) { val p = r[i]; val q = r[(i + 1) % r.size]; a += p.lng * q.lat - q.lng * p.lat }
        return a / 2
    }

    /** Writes .shp + .shx for one geometry type. Returns (shp, shx). */
    private fun shpFiles(shapes: List<ExportShape>, type: ShapeType): Pair<ByteArray, ByteArray> {
        val shpType = when (type) { ShapeType.POINT -> 1; ShapeType.DISTANCE -> 3; ShapeType.AREA -> 5 }
        val parts: List<List<LatLng>> = shapes.map { s ->
            when (type) {
                ShapeType.AREA -> s.closedRing.let { r -> if (signedArea(r) > 0) r.reversed() else r } // outer ring clockwise
                else -> s.points
            }
        }
        val contents = parts.map { pts ->
            if (shpType == 1) {
                ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(1); putDouble(pts[0].lng); putDouble(pts[0].lat)
                }.array()
            } else {
                ByteBuffer.allocate(44 + 4 + 16 * pts.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(shpType)
                    putDouble(pts.minOf { it.lng }); putDouble(pts.minOf { it.lat })
                    putDouble(pts.maxOf { it.lng }); putDouble(pts.maxOf { it.lat })
                    putInt(1); putInt(pts.size); putInt(0)
                    pts.forEach { putDouble(it.lng); putDouble(it.lat) }
                }.array()
            }
        }
        val all = parts.flatten()
        fun header(fileLenBytes: Int): ByteArray = ByteBuffer.allocate(100).apply {
            order(ByteOrder.BIG_ENDIAN); putInt(9994); repeat(5) { putInt(0) }; putInt(fileLenBytes / 2)
            order(ByteOrder.LITTLE_ENDIAN); putInt(1000); putInt(shpType)
            putDouble(all.minOfOrNull { it.lng } ?: 0.0); putDouble(all.minOfOrNull { it.lat } ?: 0.0)
            putDouble(all.maxOfOrNull { it.lng } ?: 0.0); putDouble(all.maxOfOrNull { it.lat } ?: 0.0)
            repeat(4) { putDouble(0.0) }
        }.array()

        val shpLen = 100 + contents.sumOf { 8 + it.size }
        val shp = ByteArrayOutputStream()
        val shx = ByteArrayOutputStream()
        shp.write(header(shpLen))
        shx.write(header(100 + 8 * contents.size))
        var offset = 100
        contents.forEachIndexed { i, c ->
            shp.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(i + 1).putInt(c.size / 2).array())
            shp.write(c)
            shx.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(offset / 2).putInt(c.size / 2).array())
            offset += 8 + c.size
        }
        return shp.toByteArray() to shx.toByteArray()
    }

    /**
     * A ZIP with one shapefile set per geometry type found (fields, distances, markers),
     * each with .shp, .shx, .dbf, .prj and .cpg files.
     */
    fun shapefileZip(shapes: List<ExportShape>, baseName: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
            val groups = listOf(ShapeType.AREA to "fields", ShapeType.DISTANCE to "distances", ShapeType.POINT to "markers")
            for ((type, suffix) in groups) {
                val list = shapes.filter { it.type == type && it.points.isNotEmpty() }
                if (list.isEmpty()) continue
                val name = "${baseName}_$suffix"
                val (shp, shx) = shpFiles(list, type)
                put("$name.shp", shp); put("$name.shx", shx); put("$name.dbf", dbf(list))
                put("$name.prj", PRJ_WGS84.toByteArray()); put("$name.cpg", "UTF-8".toByteArray())
            }
        }
        return out.toByteArray()
    }
}
