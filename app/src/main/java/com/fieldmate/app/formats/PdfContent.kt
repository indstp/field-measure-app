package com.fieldmate.app.formats

import kotlin.math.abs
import kotlin.math.hypot

/** One closed outline drawn on a PDF page, in page points (y up). [ring] is x, y, x, y… without the closing point. */
internal class PdfOutline(val ring: DoubleArray, val group: String?, val color: Int, val stroked: Boolean)

/** One piece of text on a PDF page. ([x], [y]) is the middle of the text. */
internal class PdfText(val text: String, val x: Double, val y: Double, val group: String?, val color: Int)

/**
 * Runs the drawing commands of a PDF page and collects the closed outlines and the texts, each with the
 * PDF layer ("optional content group") it is on and its colour. Pictures and open lines are skipped.
 */
internal class PdfContent(private val pdf: PdfObjects) {
    val outlines = ArrayList<PdfOutline>()
    val texts = ArrayList<PdfText>()

    /** [a b c d e f] as in the PDF format: x' = a·x + c·y + e, y' = b·x + d·y + f. */
    private class Matrix(val a: Double, val b: Double, val c: Double, val d: Double, val e: Double, val f: Double) {
        /** This transform first, then [m]. */
        fun then(m: Matrix) = Matrix(
            a * m.a + b * m.c, a * m.b + b * m.d, c * m.a + d * m.c, c * m.b + d * m.d,
            e * m.a + f * m.c + m.e, e * m.b + f * m.d + m.f,
        )
        fun x(px: Double, py: Double) = a * px + c * py + e
        fun y(px: Double, py: Double) = b * px + d * py + f
    }

    private class Font(val twoByte: Boolean, val unicode: Map<Int, String>, val widths: Map<Int, Double>, val defaultWidth: Double)

    private data class State(
        val ctm: Matrix,
        val stroke: Int = 0xFF000000.toInt(),
        val fill: Int = 0xFF000000.toInt(),
        val font: Font? = null,
        val size: Double = 1.0,
        val charSpace: Double = 0.0,
        val wordSpace: Double = 0.0,
        val stretch: Double = 1.0,
        val leading: Double = 0.0,
        val rise: Double = 0.0,
    )

    /** Text drawn by one command. Map programs often draw a number digit by digit, so pieces are joined later. */
    private class Piece(
        val text: String, val x0: Double, val y0: Double, val x1: Double, val y1: Double,
        val upX: Double, val upY: Double, val group: String?, val color: Int,
    )

    private val pieces = ArrayList<Piece>()
    private val fonts = HashMap<Any, Font>()

    fun run(page: Map<String, Any?>) {
        val contents = pdf.resolve(page["Contents"])
        val streams = (if (contents is List<*>) contents.map { pdf.resolve(it) } else listOf(contents)).filterIsInstance<PdfStream>()
        val out = java.io.ByteArrayOutputStream()
        streams.forEach { out.write(pdf.decode(it)); out.write(10) }
        execute(out.toByteArray(), pdf.dict(pdf.inherited(page, "Resources")).orEmpty(), State(Matrix(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)), null, 0)
        joinPieces()
    }

    private fun execute(data: ByteArray, resources: Map<String, Any?>, start: State, startGroup: String?, depth: Int) {
        val lexer = PdfLexer(data, refs = false)
        val args = ArrayList<Any?>()
        var s = start
        val saved = ArrayList<State>()
        val groups = ArrayList<String?>().apply { add(startGroup) }
        val subpaths = ArrayList<MutableList<Double>>()
        val closed = ArrayList<Boolean>()
        var tm = Matrix(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
        var line = tm

        fun num(i: Int) = args.getOrNull(i) as? Double ?: 0.0
        fun last(fromEnd: Int) = num(args.size - fromEnd)
        fun point(x: Double, y: Double) { subpaths.lastOrNull()?.apply { add(s.ctm.x(x, y)); add(s.ctm.y(x, y)) } }
        fun moveTo(x: Double, y: Double) { subpaths += ArrayList<Double>(); closed += false; point(x, y) }
        fun close() { if (closed.isNotEmpty()) closed[closed.size - 1] = true }
        fun paint(stroke: Boolean, fill: Boolean) {
            for (i in subpaths.indices) addOutline(subpaths[i], closed[i] || fill, groups.last(), if (stroke) s.stroke else s.fill, stroke)
            subpaths.clear(); closed.clear()
        }
        fun nextLine(dx: Double, dy: Double) { line = Matrix(1.0, 0.0, 0.0, 1.0, dx, dy).then(line); tm = line }
        fun show(value: Any?) {
            val bytes = (value as? PdfString)?.bytes ?: return
            val text = StringBuilder()
            var advance = 0.0
            val font = s.font
            var i = 0
            while (i < bytes.size) {
                var code = bytes[i++].toInt() and 0xFF
                if (font?.twoByte == true && i < bytes.size) code = code * 256 + (bytes[i++].toInt() and 0xFF)
                text.append(font?.unicode?.get(code) ?: if (font?.twoByte == true) "" else code.toChar().toString())
                val width = font?.widths?.get(code) ?: font?.defaultWidth ?: 0.55
                advance += (width * s.size + s.charSpace + if (code == 32 && font?.twoByte != true) s.wordSpace else 0.0) * s.stretch
            }
            val m = tm.then(s.ctm)
            if (text.isNotBlank()) {
                pieces += Piece(
                    text.toString(), m.x(0.0, s.rise), m.y(0.0, s.rise), m.x(advance, s.rise), m.y(advance, s.rise),
                    m.c * s.size, m.d * s.size, groups.last(), s.fill,
                )
            }
            tm = Matrix(1.0, 0.0, 0.0, 1.0, advance, 0.0).then(tm)
        }

        while (true) {
            val t = lexer.next()
            if (t === PdfLexer.End) break
            if (t !is PdfWord) { args += t; if (args.size > 4000) args.clear(); continue }
            when (t.value) {
                "q" -> if (saved.size < 500) saved += s
                "Q" -> if (saved.isNotEmpty()) s = saved.removeAt(saved.size - 1)
                "cm" -> s = s.copy(ctm = Matrix(num(0), num(1), num(2), num(3), num(4), num(5)).then(s.ctm))

                "m" -> moveTo(num(0), num(1))
                "l" -> point(num(0), num(1))
                "c", "v", "y" -> curve(subpaths.lastOrNull(), s.ctm, t.value, args.map { it as? Double ?: 0.0 })
                "h" -> close()
                "re" -> {
                    val x = num(0); val y = num(1); val w = num(2); val h = num(3)
                    moveTo(x, y); point(x + w, y); point(x + w, y + h); point(x, y + h); close()
                }
                "S" -> paint(stroke = true, fill = false)
                "s" -> { close(); paint(stroke = true, fill = false) }
                "f", "F", "f*" -> paint(stroke = false, fill = true)
                "B", "B*" -> paint(stroke = true, fill = true)
                "b", "b*" -> { close(); paint(stroke = true, fill = true) }
                "n" -> { subpaths.clear(); closed.clear() }

                "G", "RG", "K", "SC", "SCN" -> color(args)?.let { s = s.copy(stroke = it) }
                "g", "rg", "k", "sc", "scn" -> color(args)?.let { s = s.copy(fill = it) }

                "BT" -> { tm = Matrix(1.0, 0.0, 0.0, 1.0, 0.0, 0.0); line = tm }
                "Tf" -> s = s.copy(font = font(resources, (args.getOrNull(0) as? PdfName)?.value), size = num(1))
                "Tc" -> s = s.copy(charSpace = num(0))
                "Tw" -> s = s.copy(wordSpace = num(0))
                "Tz" -> s = s.copy(stretch = num(0) / 100)
                "TL" -> s = s.copy(leading = num(0))
                "Ts" -> s = s.copy(rise = num(0))
                "Td" -> nextLine(num(0), num(1))
                "TD" -> { s = s.copy(leading = -num(1)); nextLine(num(0), num(1)) }
                "Tm" -> { line = Matrix(num(0), num(1), num(2), num(3), num(4), num(5)); tm = line }
                "T*" -> nextLine(0.0, -s.leading)
                "Tj" -> show(args.lastOrNull())
                "'" -> { nextLine(0.0, -s.leading); show(args.lastOrNull()) }
                "\"" -> { s = s.copy(wordSpace = last(3), charSpace = last(2)); nextLine(0.0, -s.leading); show(args.lastOrNull()) }
                "TJ" -> (args.lastOrNull() as? List<*>)?.forEach { item ->
                    if (item is Double) tm = Matrix(1.0, 0.0, 0.0, 1.0, -item / 1000 * s.size * s.stretch, 0.0).then(tm) else show(item)
                }

                "BDC", "BMC" -> groups += (if ((args.getOrNull(0) as? PdfName)?.value == "OC") groupName(resources, args.getOrNull(1)) else null) ?: groups.last()
                "EMC" -> if (groups.size > 1) groups.removeAt(groups.size - 1)
                "Do" -> (args.getOrNull(0) as? PdfName)?.let { name ->
                    val form = pdf.resolve(pdf.dict(resources["XObject"])?.get(name.value)) as? PdfStream
                    if (form != null && pdf.name(form.dict["Subtype"]) == "Form" && depth < 12) {
                        val m = pdf.numbers(form.dict["Matrix"])
                        val inner = if (m.size == 6) s.copy(ctm = Matrix(m[0], m[1], m[2], m[3], m[4], m[5]).then(s.ctm)) else s
                        val group = pdf.dict(form.dict["OC"])?.let { groupTitle(it) } ?: groups.last()
                        execute(pdf.decode(form), pdf.dict(form.dict["Resources"]) ?: resources, inner, group, depth + 1)
                    }
                }
                "BI" -> skipInlineImage(data, lexer)
            }
            args.clear()
        }
    }

    private fun skipInlineImage(data: ByteArray, lexer: PdfLexer) {
        var p = lexer.pos
        while (true) {
            p = PdfObjects.indexOf(data, "EI", p)
            if (p < 0) { lexer.pos = data.size; return }
            val before = data.getOrNull(p - 1)?.toInt() ?: 0
            val after = data.getOrNull(p + 2)?.toInt() ?: 32
            p += 2
            if ((before == 32 || before == 10 || before == 13) && (after == 32 || after == 10 || after == 13)) { lexer.pos = p; return }
        }
    }

    private fun groupName(resources: Map<String, Any?>, key: Any?): String? {
        val name = (key as? PdfName)?.value ?: return null
        return pdf.dict(pdf.dict(resources["Properties"])?.get(name))?.let { groupTitle(it) } ?: name
    }

    private fun groupTitle(ocg: Map<String, Any?>): String? {
        val b = (pdf.resolve(ocg["Name"]) as? PdfString)?.bytes ?: return null
        return if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) String(b, 2, b.size - 2, Charsets.UTF_16BE)
        else String(b, Charsets.ISO_8859_1)
    }

    private fun color(args: List<Any?>): Int? {
        val v = args.filterIsInstance<Double>().map { it.coerceIn(0.0, 1.0) }
        val (r, g, b) = when (v.size) {
            1 -> Triple(v[0], v[0], v[0])
            3 -> Triple(v[0], v[1], v[2])
            4 -> Triple((1 - v[0]) * (1 - v[3]), (1 - v[1]) * (1 - v[3]), (1 - v[2]) * (1 - v[3]))
            else -> return null
        }
        fun c(x: Double) = Math.round(x * 255).toInt()
        return 0xFF000000.toInt() or (c(r) shl 16) or (c(g) shl 8) or c(b)
    }

    /** Adds a curved side as short straight pieces. */
    private fun curve(path: MutableList<Double>?, m: Matrix, op: String, v: List<Double>) {
        if (path == null || path.size < 2 || v.size < (if (op == "c") 6 else 4)) return
        val x0 = path[path.size - 2]; val y0 = path[path.size - 1]
        fun px(i: Int) = m.x(v[i], v[i + 1])
        fun py(i: Int) = m.y(v[i], v[i + 1])
        val x3: Double; val y3: Double; val x1: Double; val y1: Double; val x2: Double; val y2: Double
        when (op) {
            "c" -> { x1 = px(0); y1 = py(0); x2 = px(2); y2 = py(2); x3 = px(4); y3 = py(4) }
            "v" -> { x1 = x0; y1 = y0; x2 = px(0); y2 = py(0); x3 = px(2); y3 = py(2) }
            else -> { x1 = px(0); y1 = py(0); x3 = px(2); y3 = py(2); x2 = x3; y2 = y3 }
        }
        for (i in 1..8) {
            val t = i / 8.0; val u = 1 - t
            path += u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3
            path += u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3
        }
    }

    private fun addOutline(path: List<Double>, isClosed: Boolean, group: String?, color: Int, stroked: Boolean) {
        val pts = ArrayList<Double>(path.size)
        for (i in path.indices step 2) {
            val n = pts.size
            if (n >= 2 && abs(pts[n - 2] - path[i]) < 1e-6 && abs(pts[n - 1] - path[i + 1]) < 1e-6) continue
            pts += path[i]; pts += path[i + 1]
        }
        val n = pts.size
        val returns = n >= 8 && hypot(pts[0] - pts[n - 2], pts[1] - pts[n - 1]) < 0.01
        if (returns) { pts.removeAt(n - 1); pts.removeAt(n - 2) }
        if (pts.size < 6 || !(isClosed || returns)) return
        if (outlines.size >= MAX_OUTLINES) throw Readers.UnsupportedFile("This PDF is too large")
        outlines += PdfOutline(pts.toDoubleArray(), group, color, stroked)
    }

    // ---------------- Text ----------------

    private fun font(resources: Map<String, Any?>, name: String?): Font? {
        val ref = pdf.dict(resources["Font"])?.get(name ?: return null) ?: return null
        return fonts.getOrPut(ref) {
            val f = pdf.dict(ref) ?: return null
            val unicode = (pdf.resolve(f["ToUnicode"]) as? PdfStream)?.let { s -> runCatching { toUnicode(pdf.decode(s)) }.getOrNull() }.orEmpty()
            if (pdf.name(f["Subtype"]) == "Type0") {
                val inner = pdf.dict(pdf.array(f["DescendantFonts"])?.firstOrNull()).orEmpty()
                Font(true, unicode, compositeWidths(pdf.array(inner["W"]).orEmpty()), (pdf.number(inner["DW"]) ?: 1000.0) / 1000)
            } else {
                val first = pdf.number(f["FirstChar"])?.toInt() ?: 0
                val widths = pdf.numbers(f["Widths"]).mapIndexed { i, w -> first + i to w / 1000 }.toMap()
                Font(false, unicode, widths, 0.55)
            }
        }
    }

    private fun compositeWidths(w: List<Any?>): Map<Int, Double> {
        val out = HashMap<Int, Double>()
        var i = 0
        while (i + 1 < w.size) {
            val first = pdf.number(w[i])?.toInt() ?: break
            val list = pdf.array(w[i + 1])
            if (list != null) {
                list.forEachIndexed { k, v -> out[first + k] = (pdf.number(v) ?: 0.0) / 1000 }
                i += 2
            } else {
                val last = pdf.number(w[i + 1])?.toInt() ?: break
                val width = (pdf.number(w.getOrNull(i + 2)) ?: 0.0) / 1000
                for (c in first..minOf(last, first + 65535)) out[c] = width
                i += 3
            }
        }
        return out
    }

    /** Reads the table that says which letters the codes of a font stand for. */
    private fun toUnicode(data: ByteArray): Map<Int, String> {
        val out = HashMap<Int, String>()
        val lexer = PdfLexer(data, refs = false)
        val args = ArrayList<Any?>()
        fun code(v: Any?) = (v as? PdfString)?.bytes?.fold(0) { a, b -> a * 256 + (b.toInt() and 0xFF) } ?: 0
        fun text(v: Any?) = (v as? PdfString)?.bytes?.let { String(it, Charsets.UTF_16BE) }.orEmpty()
        while (true) {
            val t = lexer.next()
            if (t === PdfLexer.End) return out
            if (t !is PdfWord) { args += t; continue }
            when (t.value) {
                "endbfchar" -> for (i in 0 until args.size - 1 step 2) out[code(args[i])] = text(args[i + 1])
                "endbfrange" -> for (i in 0 until args.size - 2 step 3) {
                    val from = code(args[i])
                    val to = minOf(code(args[i + 1]), from + 65535)
                    val target = args[i + 2]
                    if (target is List<*>) target.forEachIndexed { k, v -> out[from + k] = text(v) }
                    else text(target).takeIf { it.isNotEmpty() }?.let { s ->
                        for (c in from..to) out[c] = s.dropLast(1) + (s.last() + (c - from))
                    }
                }
            }
            args.clear()
        }
    }

    /** Joins pieces that follow each other on one line, so "5" and "1" become "51". */
    private fun joinPieces() {
        var i = 0
        while (i < pieces.size) {
            val first = pieces[i]
            var last = first
            val text = StringBuilder(first.text)
            i++
            while (i < pieces.size) {
                val p = pieces[i]
                val height = hypot(p.upX, p.upY)
                val gap = hypot(p.x0 - last.x1, p.y0 - last.y1)
                if (p.group != last.group || p.color != last.color || gap > 0.3 * height) break
                text.append(p.text)
                last = p
                i++
            }
            // Digits are about 0.7 of the font size tall, so their middle is 0.35 above the line.
            texts += PdfText(
                text.toString().trim(),
                (first.x0 + last.x1) / 2 + first.upX * 0.35, (first.y0 + last.y1) / 2 + first.upY * 0.35,
                first.group, first.color,
            )
        }
        pieces.clear()
    }

    private companion object { const val MAX_OUTLINES = 60_000 }
}
