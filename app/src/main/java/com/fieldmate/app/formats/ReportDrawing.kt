package com.fieldmate.app.formats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.data.UserSettings
import com.fieldmate.app.geo.AreaUnit
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.Units
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

/** Draws a measured shape with side lengths, a north arrow and a scale bar (for PDF and images). */
object ReportDrawing {

    private fun paint(color: Int, size: Float = 0f, bold: Boolean = false, style: Paint.Style = Paint.Style.FILL) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size; isFakeBoldText = bold; this.style = style
        }

    /** Local metre coordinates around the centre (good enough for drawing one field). */
    private fun project(points: List<LatLng>): List<Pair<Double, Double>> {
        val lat0 = points.sumOf { it.lat } / points.size
        val lng0 = points.sumOf { it.lng } / points.size
        val mPerDegLat = 111_320.0
        val mPerDegLng = 111_320.0 * cos(Math.toRadians(lat0))
        return points.map { ((it.lng - lng0) * mPerDegLng) to ((it.lat - lat0) * mPerDegLat) }
    }

    fun drawShape(c: Canvas, box: RectF, s: ExportShape, settings: UserSettings, scale: Float) {
        val pts = s.points
        if (pts.isEmpty()) return
        val frame = paint(0xFFDDDDDD.toInt(), style = Paint.Style.STROKE).apply { strokeWidth = 1f * scale }
        c.drawRect(box, frame)
        val pmPts = s.placemarks.map { LatLng(it.lat, it.lng) }
        val all = project(pts + pmPts)
        val m = all.take(pts.size)
        val minX = all.minOf { it.first }; val maxX = all.maxOf { it.first }
        val minY = all.minOf { it.second }; val maxY = all.maxOf { it.second }
        val w = (maxX - minX).coerceAtLeast(1.0); val h = (maxY - minY).coerceAtLeast(1.0)
        val pad = 40f * scale
        val k = minOf((box.width() - 2 * pad) / w, (box.height() - 2 * pad) / h).toFloat()
        val ox = box.centerX() - ((minX + maxX) / 2 * k).toFloat()
        val oy = box.centerY() + ((minY + maxY) / 2 * k).toFloat()
        val xy = m.map { (x, y) -> (ox + x * k).toFloat() to (oy - y * k).toFloat() }

        val color = s.shape.color or 0xFF000000.toInt()
        if (s.type == ShapeType.POINT || xy.size == 1) {
            c.drawCircle(box.centerX(), box.centerY(), 10f * scale, paint(color))
        } else {
            val path = Path()
            path.moveTo(xy[0].first, xy[0].second)
            xy.drop(1).forEach { path.lineTo(it.first, it.second) }
            if (s.type == ShapeType.AREA) {
                path.close()
                c.drawPath(path, paint((color and 0x00FFFFFF) or 0x40000000))
            }
            c.drawPath(path, paint(color, style = Paint.Style.STROKE).apply { strokeWidth = 2.5f * scale; strokeJoin = Paint.Join.ROUND })
            xy.forEach { (x, y) -> c.drawCircle(x, y, 4f * scale, paint(color)) }

            // Side lengths along each side.
            val text = paint(0xFF222222.toInt(), 10f * scale, bold = true).apply { textAlign = Paint.Align.CENTER }
            val n = if (s.type == ShapeType.AREA) xy.size else xy.size - 1
            for (i in 0 until n) {
                val (x1, y1) = xy[i]; val (x2, y2) = xy[(i + 1) % xy.size]
                if (hypot(x2 - x1, y2 - y1) < 40f * scale) continue
                var angle = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())).toFloat()
                if (angle > 90f) angle -= 180f
                if (angle < -90f) angle += 180f
                c.save()
                c.translate((x1 + x2) / 2, (y1 + y2) / 2)
                c.rotate(angle)
                c.drawText(Units.formatDistance(Geo.distance(pts[i], pts[(i + 1) % pts.size]), settings.distanceUnit), 0f, -6f * scale, text)
                c.restore()
            }
            // Corner numbers.
            val num = paint(0xFF555555.toInt(), 9f * scale)
            xy.forEachIndexed { i, (x, y) -> c.drawText("${i + 1}", x + 6f * scale, y - 6f * scale, num) }
        }

        // Placemarks: blue pins with their names.
        if (s.placemarks.isNotEmpty()) {
            val pin = paint(0xFF1A73E8.toInt())
            val ring = paint(Color.WHITE, style = Paint.Style.STROKE).apply { strokeWidth = 1.5f * scale }
            val label = paint(0xFF0B3D91.toInt(), 10f * scale, bold = true)
            all.drop(pts.size).forEachIndexed { i, (x0, y0) ->
                val x = (ox + x0 * k).toFloat(); val y = (oy - y0 * k).toFloat()
                c.drawCircle(x, y - 9f * scale, 6f * scale, pin)
                c.drawCircle(x, y - 9f * scale, 6f * scale, ring)
                c.drawLine(x, y - 3f * scale, x, y, pin.apply { strokeWidth = 2f * scale })
                c.drawText(s.placemarks[i].name.take(20), x + 8f * scale, y - 12f * scale, label)
            }
        }

        // North arrow.
        val nx = box.right - 24f * scale; val ny = box.top + 18f * scale
        val arrow = Path().apply {
            moveTo(nx, ny); lineTo(nx - 7f * scale, ny + 20f * scale); lineTo(nx, ny + 15f * scale); lineTo(nx + 7f * scale, ny + 20f * scale); close()
        }
        c.drawPath(arrow, paint(0xFF333333.toInt()))
        c.drawText("N", nx - 4f * scale, ny + 34f * scale, paint(0xFF333333.toInt(), 11f * scale, bold = true))

        // Scale bar.
        if (s.type != ShapeType.POINT && k > 0) {
            val target = (box.width() / 4) / k
            val p10 = 10.0.pow(kotlin.math.floor(log10(target.toDouble())))
            val nice = listOf(1.0, 2.0, 5.0, 10.0).map { it * p10 }.last { it <= target }
            val len = (nice * k).toFloat()
            val bx = box.left + 16f * scale; val by = box.bottom - 16f * scale
            val bar = paint(0xFF333333.toInt(), style = Paint.Style.STROKE).apply { strokeWidth = 2f * scale }
            c.drawLine(bx, by, bx + len, by, bar)
            c.drawLine(bx, by - 5f * scale, bx, by + 1f * scale, bar)
            c.drawLine(bx + len, by - 5f * scale, bx + len, by + 1f * scale, bar)
            val label = if (nice >= 1000) "${(nice / 1000).toInt()} km" else "${nice.toInt()} m"
            c.drawText(label, bx, by - 8f * scale, paint(0xFF333333.toInt(), 9f * scale))
        }
    }

    private fun measurementLines(s: ExportShape, settings: UserSettings): List<String> {
        val sh = s.shape
        val lines = mutableListOf<String>()
        when (s.type) {
            ShapeType.AREA -> {
                val units = (listOf(settings.areaUnit) + listOf(AreaUnit.HECTARE, AreaUnit.ACRE, AreaUnit.BIGHA, AreaUnit.SQ_M)).distinct()
                lines += "Area: " + units.joinToString("  ·  ") { Units.formatArea(sh.areaSqM, it, settings.bighaSqFt) }
                lines += "Perimeter: " + Units.formatDistance(sh.lengthM, settings.distanceUnit)
            }
            ShapeType.DISTANCE -> lines += "Length: " + Units.formatDistance(sh.lengthM, settings.distanceUnit)
            ShapeType.POINT -> {
                val p = s.points[0]
                lines += String.format(Locale.US, "Location: %.7f, %.7f", p.lat, p.lng)
            }
        }
        if (s.type == ShapeType.AREA && settings.rate > 0) {
            val v = com.fieldmate.app.geo.Money.value(sh.areaSqM, settings.rate, settings.rateUnit, settings.bighaSqFt)
            lines += "Estimated value: " + com.fieldmate.app.geo.Money.format(v, settings.currency) +
                " (at " + com.fieldmate.app.geo.Money.format(settings.rate, settings.currency) + " per " + settings.rateUnit.short + ")"
        }
        if (sh.surveyNo.isNotBlank()) lines += "Survey / khasra no.: ${sh.surveyNo}"
        if (sh.owner.isNotBlank()) lines += "Owner: ${sh.owner}"
        if (sh.crop.isNotBlank()) lines += "Crop: ${sh.crop}"
        if (sh.notes.isNotBlank()) lines += "Notes: " + sh.notes.replace('\n', ' ').let { if (it.length > 110) it.take(107) + "..." else it }
        s.folder?.let { lines += "Folder: $it" }
        if (sh.tags.isNotBlank()) lines += "Tags: ${sh.tags}"
        return lines
    }

    /** Multi-page A4 PDF: a summary page (for several shapes) and one page per shape. */
    fun pdf(shapes: List<ExportShape>, settings: UserSettings, out: OutputStream, photos: Map<Long, List<java.io.File>> = emptyMap()) {
        val doc = PdfDocument()
        val pageW = 595; val pageH = 842
        var pageNo = 1
        val title = paint(Color.BLACK, 18f, bold = true)
        val body = paint(0xFF222222.toInt(), 10.5f)
        val small = paint(0xFF666666.toInt(), 8.5f)
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())

        fun footer(c: Canvas) {
            c.drawText("FieldMate · $date · page $pageNo", 40f, pageH - 24f, small)
        }

        /** Photos of a field, four to a page. */
        fun photoPages(s: ExportShape) {
            val files = photos[s.shape.id].orEmpty()
            files.chunked(4).forEachIndexed { pi, chunk ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
                val c = page.canvas
                c.drawText("${s.name.take(50)} – photos" + if (files.size > 4) " (${pi + 1})" else "", 40f, 60f, title)
                val cellW = (pageW - 100f) / 2; val cellH = (pageH - 150f) / 2
                chunk.forEachIndexed { i, f ->
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                    val bmp = android.graphics.BitmapFactory.decodeFile(f.path, opts) ?: return@forEachIndexed
                    val x0 = 40f + (i % 2) * (cellW + 20f); val y0 = 80f + (i / 2) * (cellH + 10f)
                    val k = minOf(cellW / bmp.width, cellH / bmp.height)
                    val w = bmp.width * k; val h = bmp.height * k
                    c.drawBitmap(bmp, null, RectF(x0, y0, x0 + w, y0 + h), null)
                    bmp.recycle()
                }
                footer(c); doc.finishPage(page); pageNo++
            }
        }

        if (shapes.size > 1) {
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            var c = page.canvas
            c.drawText("Summary of ${shapes.size} items", 40f, 60f, title)
            var y = 90f
            val bold = paint(Color.BLACK, 10.5f, bold = true)
            fun headerRow() {
                c.drawText("Name", 40f, y, bold); c.drawText("Area", 300f, y, bold); c.drawText("Perimeter / length", 430f, y, bold)
                y += 18f
            }
            headerRow()
            for (s in shapes) {
                if (y > pageH - 60) {
                    footer(c); doc.finishPage(page); pageNo++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
                    c = page.canvas; y = 60f; headerRow()
                }
                c.drawText(s.name.take(45), 40f, y, body)
                if (s.type == ShapeType.AREA) c.drawText(Units.formatArea(s.shape.areaSqM, settings.areaUnit, settings.bighaSqFt), 300f, y, body)
                if (s.type != ShapeType.POINT) c.drawText(Units.formatDistance(s.shape.lengthM, settings.distanceUnit), 430f, y, body)
                y += 16f
            }
            val total = shapes.filter { it.type == ShapeType.AREA }.sumOf { it.shape.areaSqM }
            y += 8f
            c.drawText("Total area: " + Units.formatArea(total, settings.areaUnit, settings.bighaSqFt), 40f, y, bold)
            footer(c); doc.finishPage(page); pageNo++
        }

        for (s in shapes) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            val c = page.canvas
            c.drawText(s.name.take(60), 40f, 60f, title)
            var y = 84f
            measurementLines(s, settings).forEach { c.drawText(it, 40f, y, body); y += 15f }
            val box = RectF(40f, y + 6f, pageW - 40f, y + 6f + 400f)
            drawShape(c, box, s, settings, 1f)
            y = box.bottom + 24f
            c.drawText("Corner coordinates (latitude, longitude)", 40f, y, paint(Color.BLACK, 10.5f, bold = true))
            y += 15f
            val perCol = ((pageH - 50 - y) / 12f).toInt().coerceAtLeast(1)
            s.points.take(perCol * 3).forEachIndexed { i, p ->
                val colX = 40f + (i / perCol) * 175f
                val rowY = y + (i % perCol) * 12f
                c.drawText(String.format(Locale.US, "%d. %.7f, %.7f", i + 1, p.lat, p.lng), colX, rowY, small)
            }
            if (s.points.size > perCol * 3) c.drawText("… ${s.points.size - perCol * 3} more points", 40f, pageH - 40f, small)
            if (s.placemarks.isNotEmpty()) {
                footer(c)
                doc.finishPage(page)
                pageNo++
                val pmPage = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
                val pc = pmPage.canvas
                pc.drawText("${s.name.take(50)} – placemarks", 40f, 60f, title)
                var py = 90f
                s.placemarks.forEach { pm ->
                    if (py < pageH - 50) {
                        pc.drawText(String.format(Locale.US, "%s   %.7f, %.7f", pm.name.take(40), pm.lat, pm.lng), 40f, py, body)
                        py += 15f
                    }
                }
                footer(pc)
                doc.finishPage(pmPage)
                pageNo++
                photoPages(s)
                continue
            }
            footer(c)
            doc.finishPage(page)
            pageNo++
            photoPages(s)
        }
        doc.writeTo(out)
        doc.close()
    }

    /** A 1080×1350 PNG picture of one shape with its measurements. */
    fun png(s: ExportShape, settings: UserSettings): ByteArray {
        val w = 1080; val h = 1350
        val scale = 2.2f
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.drawText(s.name.take(40), 48f, 90f, paint(Color.BLACK, 46f, bold = true))
        var y = 140f
        measurementLines(s, settings).forEach { line ->
            c.drawText(line.take(70), 48f, y, paint(0xFF333333.toInt(), 28f)); y += 40f
        }
        drawShape(c, RectF(48f, y + 10f, w - 48f, h - 80f), s, settings, scale)
        c.drawText("Made with FieldMate", 48f, h - 32f, paint(0xFF888888.toInt(), 24f))
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
