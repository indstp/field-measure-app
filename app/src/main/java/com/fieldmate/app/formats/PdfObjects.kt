package com.fieldmate.app.formats

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/** A PDF name such as /Type. */
internal data class PdfName(val value: String)

/** A bare word: an operator in page content, or true, false, null and R in objects. */
internal data class PdfWord(val value: String)

internal data class PdfRef(val number: Int)

internal class PdfString(val bytes: ByteArray)

internal class PdfStream(val dict: Map<String, Any?>, val raw: ByteArray)

/**
 * Splits PDF bytes into numbers (Double), names, strings, arrays (List), dictionaries (Map) and words.
 * With [refs] on, "12 0 R" becomes a [PdfRef]; page content has no references.
 */
internal class PdfLexer(private val b: ByteArray, var pos: Int = 0, private val end: Int = b.size, private val refs: Boolean = true) {

    /** Returned by [next] when there is nothing left. */
    object End
    private object CloseArray
    private object CloseDict

    private fun isSpace(c: Int) = c == 32 || c == 10 || c == 13 || c == 9 || c == 12 || c == 0
    private fun isDelimiter(c: Int) = c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code || c == '['.code ||
        c == ']'.code || c == '{'.code || c == '}'.code || c == '/'.code || c == '%'.code

    private fun at(i: Int) = if (i < end) b[i].toInt() and 0xFF else -1

    fun skipSpace() {
        while (pos < end) {
            val c = at(pos)
            if (isSpace(c)) pos++
            else if (c == '%'.code) while (pos < end && at(pos) != 10 && at(pos) != 13) pos++
            else return
        }
    }

    fun next(): Any? = when (val t = token(0)) {
        CloseArray, CloseDict -> next()
        else -> t
    }

    private fun token(depth: Int): Any? {
        if (depth > 60) throw IllegalArgumentException("PDF objects are nested too deeply")
        skipSpace()
        val c = at(pos)
        return when {
            c == -1 -> End
            c == '/'.code -> { pos++; PdfName(name()) }
            c == '('.code -> literal()
            c == '<'.code -> if (at(pos + 1) == '<'.code) { pos += 2; dict(depth) } else hex()
            c == '>'.code -> { pos += if (at(pos + 1) == '>'.code) 2 else 1; CloseDict }
            c == '['.code -> { pos++; array(depth) }
            c == ']'.code -> { pos++; CloseArray }
            c == '{'.code || c == '}'.code || c == ')'.code -> { pos++; PdfWord(c.toChar().toString()) }
            else -> word()
        }
    }

    private fun chunk(): String {
        val start = pos
        while (pos < end && !isSpace(at(pos)) && !isDelimiter(at(pos))) pos++
        return String(b, start, pos - start, Charsets.ISO_8859_1)
    }

    private fun name(): String {
        val s = chunk()
        if ('#' !in s) return s
        return Regex("#([0-9A-Fa-f]{2})").replace(s) { it.groupValues[1].toInt(16).toChar().toString() }
    }

    private fun word(): Any? {
        val s = chunk()
        val first = s[0]
        if (first.isDigit() || first == '-' || first == '+' || first == '.') {
            val n = s.toDoubleOrNull() ?: return 0.0
            if (refs && first.isDigit() && '.' !in s) reference(n.toInt())?.let { return it }
            return n
        }
        return when (s) {
            "true" -> true
            "false" -> false
            "null" -> null
            else -> PdfWord(s)
        }
    }

    /** Looks ahead for the "0 R" of "12 0 R". */
    private fun reference(number: Int): PdfRef? {
        var p = pos
        while (isSpace(at(p))) p++
        val gen = p
        while (at(p) in '0'.code..'9'.code) p++
        if (p == gen || !isSpace(at(p))) return null
        while (isSpace(at(p))) p++
        if (at(p) != 'R'.code || (p + 1 < end && !isSpace(at(p + 1)) && !isDelimiter(at(p + 1)))) return null
        pos = p + 1
        return PdfRef(number)
    }

    private fun array(depth: Int): List<Any?> {
        val out = ArrayList<Any?>()
        while (true) {
            val t = token(depth + 1)
            if (t === CloseArray || t === End) return out
            if (t !== CloseDict) out += t
        }
    }

    private fun dict(depth: Int): Map<String, Any?> {
        val out = HashMap<String, Any?>()
        while (true) {
            val key = token(depth + 1)
            if (key === CloseDict || key === End) return out
            if (key !is PdfName) continue
            val value = token(depth + 1)
            if (value === CloseDict || value === End) return out
            out[key.value] = value
        }
    }

    private fun hex(): PdfString {
        pos++
        val out = ByteArrayOutputStream()
        var high = -1
        while (pos < end) {
            val c = at(pos++)
            if (c == '>'.code) break
            val d = Character.digit(c, 16)
            if (d < 0) continue
            if (high < 0) high = d else { out.write(high * 16 + d); high = -1 }
        }
        if (high >= 0) out.write(high * 16)
        return PdfString(out.toByteArray())
    }

    private fun literal(): PdfString {
        pos++
        val out = ByteArrayOutputStream()
        var level = 1
        while (pos < end) {
            val c = at(pos++)
            when (c) {
                '('.code -> { level++; out.write(c) }
                ')'.code -> { if (--level == 0) break; out.write(c) }
                '\\'.code -> {
                    val e = at(pos++)
                    when (e) {
                        'n'.code -> out.write(10)
                        'r'.code -> out.write(13)
                        't'.code -> out.write(9)
                        'b'.code -> out.write(8)
                        'f'.code -> out.write(12)
                        13 -> if (at(pos) == 10) pos++
                        10, -1 -> Unit
                        in '0'.code..'7'.code -> {
                            var v = e - '0'.code
                            var n = 1
                            while (n < 3 && at(pos) in '0'.code..'7'.code) { v = v * 8 + (at(pos++) - '0'.code); n++ }
                            out.write(v and 0xFF)
                        }
                        else -> out.write(e)
                    }
                }
                else -> out.write(c)
            }
        }
        return PdfString(out.toByteArray())
    }
}

/**
 * The objects of a PDF file. It walks through the whole file instead of trusting the cross-reference
 * table, so files that were edited or slightly damaged on the way still open. A later copy of an
 * object replaces an earlier one, which is how PDF updates work.
 */
internal class PdfObjects(private val file: ByteArray) {
    private val objects = LinkedHashMap<Int, Any?>()
    val isEncrypted: Boolean = indexOf(file, "/Encrypt", 0) >= 0

    init { if (!isEncrypted) scan() }

    fun resolve(value: Any?): Any? {
        var v = value
        var hops = 0
        while (v is PdfRef && hops++ < 20) v = objects[v.number]
        return if (v is PdfRef) null else v
    }

    fun dict(value: Any?): Map<String, Any?>? = when (val v = resolve(value)) {
        is Map<*, *> -> @Suppress("UNCHECKED_CAST") (v as Map<String, Any?>)
        is PdfStream -> v.dict
        else -> null
    }

    fun array(value: Any?): List<Any?>? = resolve(value) as? List<*>
    fun number(value: Any?): Double? = resolve(value) as? Double
    fun name(value: Any?): String? = (resolve(value) as? PdfName)?.value
    fun numbers(value: Any?): List<Double> = array(value).orEmpty().mapNotNull { number(it) }

    fun pages(): List<Map<String, Any?>> = objects.values.mapNotNull { dict(it) }.filter { name(it["Type"]) == "Page" }

    /** A page setting that may be written on one of the page's parents. */
    fun inherited(page: Map<String, Any?>, key: String): Any? {
        var node: Map<String, Any?>? = page
        var hops = 0
        while (node != null && hops++ < 30) {
            resolve(node[key])?.let { return it }
            node = dict(node["Parent"])
        }
        return null
    }

    private fun scan() {
        var i = 0
        while (true) {
            i = indexOf(file, "obj", i)
            if (i < 0) return
            val number = objectNumberBefore(i)
            i += 3
            if (number == null) continue
            val lexer = PdfLexer(file, i)
            val value = lexer.next()
            i = maxOf(i, lexer.pos)
            if (value is Map<*, *>) {
                lexer.skipSpace()
                if (startsWith(file, "stream", lexer.pos)) {
                    var start = lexer.pos + 6
                    if (start < file.size && file[start] == 13.toByte()) start++
                    if (start < file.size && file[start] == 10.toByte()) start++
                    val stop = streamEnd(start, value["Length"] as? Double)
                    @Suppress("UNCHECKED_CAST")
                    val stream = PdfStream(value as Map<String, Any?>, file.copyOfRange(start, stop))
                    objects[number] = stream
                    i = stop
                    if ((value["Type"] as? PdfName)?.value == "ObjStm") runCatching { unpack(stream) }
                    continue
                }
            }
            objects[number] = value.takeIf { it !== PdfLexer.End }
        }
    }

    private fun streamEnd(start: Int, length: Double?): Int {
        if (length != null && length >= 0 && start + length <= file.size) {
            val stop = start + length.toInt()
            var p = stop
            while (p < file.size && file[p] in SPACES) p++
            if (startsWith(file, "endstream", p)) return stop
        }
        val found = indexOf(file, "endstream", start)
        return if (found < 0) file.size else found
    }

    /** Reads the "12 0 " that comes before "obj" at [at]. */
    private fun objectNumberBefore(at: Int): Int? {
        var p = at - 1
        fun spaces(): Boolean { val s = p; while (p >= 0 && file[p] in SPACES) p--; return p < s }
        fun digits(): String { val s = p; while (p >= 0 && file[p] in DIGITS) p--; return String(file, p + 1, s - p, Charsets.ISO_8859_1) }
        spaces()
        if (digits().isEmpty() || !spaces()) return null
        return digits().toIntOrNull()
    }

    /** Newer PDFs pack many small objects into one compressed stream. */
    private fun unpack(stream: PdfStream) {
        val data = decode(stream)
        val count = (stream.dict["N"] as? Double)?.toInt() ?: return
        val first = (stream.dict["First"] as? Double)?.toInt() ?: return
        val header = PdfLexer(data, 0, minOf(first, data.size), refs = false)
        repeat(count) {
            val number = header.next() as? Double ?: return
            val offset = header.next() as? Double ?: return
            objects[number.toInt()] = PdfLexer(data, first + offset.toInt()).next().takeIf { it !== PdfLexer.End }
        }
    }

    fun decode(stream: PdfStream): ByteArray {
        val filter = resolve(stream.dict["Filter"] ?: stream.dict["F"])
        val filters = (if (filter is List<*>) filter else listOfNotNull(filter)).mapNotNull { name(it) }
        val params = resolve(stream.dict["DecodeParms"] ?: stream.dict["DP"])
        return filters.foldIndexed(stream.raw) { i, data, f ->
            when (f) {
                "FlateDecode", "Fl" -> unpredict(inflate(data), dict(if (params is List<*>) params.getOrNull(i) else params))
                "ASCII85Decode", "A85" -> ascii85(data)
                "ASCIIHexDecode", "AHx" -> (PdfLexer(byteArrayOf('<'.code.toByte()) + data).next() as PdfString).bytes
                else -> throw IllegalArgumentException("PDF filter $f is not supported")
            }
        }
    }

    private fun inflate(data: ByteArray): ByteArray {
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream(data.size * 4)
            val buffer = ByteArray(64 * 1024)
            while (!inflater.finished()) {
                // A stream that is cut short still gives what could be read.
                val n = try { inflater.inflate(buffer) } catch (e: java.util.zip.DataFormatException) { 0 }
                if (n == 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_STREAM) throw Readers.UnsupportedFile("This PDF is too large")
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /** Undoes the PNG row filters some writers use before compressing. */
    private fun unpredict(data: ByteArray, params: Map<String, Any?>?): ByteArray {
        val predictor = number(params?.get("Predictor"))?.toInt() ?: 1
        if (predictor < 10 || params == null) return data
        val columns = number(params["Columns"])?.toInt() ?: 1
        val bits = (number(params["Colors"])?.toInt() ?: 1) * (number(params["BitsPerComponent"])?.toInt() ?: 8)
        val bpp = maxOf(1, bits / 8)
        val row = (columns * bits + 7) / 8
        val rows = data.size / (row + 1)
        val out = ByteArray(rows * row)
        for (r in 0 until rows) {
            val src = r * (row + 1)
            val dst = r * row
            for (i in 0 until row) {
                val left = if (i >= bpp) out[dst + i - bpp].toInt() and 0xFF else 0
                val up = if (r > 0) out[dst + i - row].toInt() and 0xFF else 0
                val upLeft = if (r > 0 && i >= bpp) out[dst + i - row - bpp].toInt() and 0xFF else 0
                val add = when (data[src].toInt()) {
                    1 -> left
                    2 -> up
                    3 -> (left + up) / 2
                    4 -> {
                        val p = left + up - upLeft
                        val a = kotlin.math.abs(p - left); val b = kotlin.math.abs(p - up); val c = kotlin.math.abs(p - upLeft)
                        if (a <= b && a <= c) left else if (b <= c) up else upLeft
                    }
                    else -> 0
                }
                out[dst + i] = (data[src + 1 + i] + add).toByte()
            }
        }
        return out
    }

    private fun ascii85(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val group = IntArray(5)
        var n = 0
        fun flush(count: Int) {
            var v = 0L
            for (i in 0 until 5) v = v * 85 + (if (i < count) group[i] else 84)
            for (i in 0 until count - 1) out.write((v shr (24 - 8 * i)).toInt() and 0xFF)
        }
        for (byte in data) {
            val c = byte.toInt() and 0xFF
            if (c == '~'.code) break
            if (c == 'z'.code && n == 0) { repeat(4) { out.write(0) }; continue }
            if (c !in 33..117) continue
            group[n++] = c - 33
            if (n == 5) { flush(5); n = 0 }
        }
        if (n > 1) flush(n)
        return out.toByteArray()
    }

    companion object {
        private const val MAX_STREAM = 120 * 1024 * 1024
        private val SPACES = setOf<Byte>(32, 10, 13, 9, 12, 0)
        private val DIGITS = ('0'.code.toByte())..('9'.code.toByte())

        fun startsWith(b: ByteArray, text: String, at: Int): Boolean =
            at >= 0 && at + text.length <= b.size && text.indices.all { b[at + it] == text[it].code.toByte() }

        fun indexOf(b: ByteArray, text: String, from: Int): Int {
            val first = text[0].code.toByte()
            for (i in from..b.size - text.length) if (b[i] == first && startsWith(b, text, i)) return i
            return -1
        }
    }
}
