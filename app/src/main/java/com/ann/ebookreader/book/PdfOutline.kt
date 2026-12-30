package com.ann.ebookreader.book

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.Inflater

/**
 * Reads the table of contents of a PDF, which Android's own renderer does not offer. Knows just enough
 * of the format to walk from the end of the file to the outline and the page tree; everything else in
 * the file is never looked at. The chapter of an entry is its page, counted from 0.
 */
object PdfOutline {

    private const val MAX_ENTRIES = 5000
    private const val MAX_DEPTH = 40

    /** Empty when there is no outline, or when the file is encrypted or damaged. */
    fun read(file: File): List<TocEntry> = try {
        Phone.open(file).use { f ->
            Reader(PdfFile(f.channel.map(FileChannel.MapMode.READ_ONLY, 0, f.channel.size()))).read()
        }
    } catch (_: Exception) {
        emptyList()
    } catch (_: StackOverflowError) {
        emptyList()
    } catch (_: OutOfMemoryError) {
        emptyList()
    }

    private class Reader(private val pdf: PdfFile) {
        private val pages = HashMap<Int, Int>()
        private val out = ArrayList<TocEntry>()
        private val seen = HashSet<Int>()
        private lateinit var root: Map<*, *>

        fun read(): List<TocEntry> {
            // Titles would have to be decrypted.
            if (pdf.trailer["Encrypt"] != null) return emptyList()
            root = pdf.get(pdf.trailer["Root"]) as? Map<*, *> ?: return emptyList()
            val outlines = pdf.get(root["Outlines"]) as? Map<*, *> ?: return emptyList()
            countPages(root["Pages"], 0)
            walk(outlines["First"], 0)
            return out
        }

        private fun countPages(node: Any?, depth: Int) {
            val ref = node as? Ref
            val dict = pdf.get(node) as? Map<*, *> ?: return
            val kids = pdf.get(dict["Kids"]) as? List<*>
            if (kids == null) {
                if (ref != null) pages.putIfAbsent(ref.number, pages.size)
            } else if (depth < MAX_DEPTH) {
                kids.forEach { countPages(it, depth + 1) }
            }
        }

        private fun walk(first: Any?, depth: Int) {
            var next = first
            while (next is Ref && seen.add(next.number) && out.size < MAX_ENTRIES) {
                val item = pdf.get(next) as? Map<*, *> ?: return
                val title = (pdf.get(item["Title"]) as? ByteArray)?.let(::text).orEmpty()
                val page = pageOf(item)
                if (title.isNotEmpty() && page != null) out += TocEntry(title, page, "", depth)
                if (depth < MAX_DEPTH) walk(item["First"], depth + 1)
                next = item["Next"]
            }
        }

        private fun pageOf(item: Map<*, *>): Int? {
            val action = pdf.get(item["A"]) as? Map<*, *>
            var dest = pdf.get(item["Dest"] ?: action?.takeIf { it["S"] == Name("GoTo") }?.get("D"))
            if (dest is Name) dest = (pdf.get(root["Dests"]) as? Map<*, *>)?.get(dest.value).let(pdf::get)
            if (dest is ByteArray) dest = named(dest, (pdf.get(root["Names"]) as? Map<*, *>)?.get("Dests"), 0)
            if (dest is Map<*, *>) dest = pdf.get(dest["D"])
            return when (val page = (dest as? List<*>)?.firstOrNull()) {
                is Ref -> pages[page.number]
                // Allowed only for other files, but written by some programs.
                is Number -> page.toInt().takeIf { it in 0 until pages.size }
                else -> null
            }
        }

        private fun named(name: ByteArray, tree: Any?, depth: Int): Any? {
            val node = pdf.get(tree) as? Map<*, *> ?: return null
            (pdf.get(node["Names"]) as? List<*>)?.let { names ->
                for (i in 0 until names.size - 1 step 2) {
                    if (name.contentEquals(pdf.get(names[i]) as? ByteArray)) return pdf.get(names[i + 1])
                }
            }
            if (depth >= MAX_DEPTH) return null
            for (kid in pdf.get(node["Kids"]) as? List<*> ?: return null) {
                val limits = (pdf.get((pdf.get(kid) as? Map<*, *>)?.get("Limits")) as? List<*>)?.map { pdf.get(it) as? ByteArray }
                val low = limits?.getOrNull(0)
                val high = limits?.getOrNull(1)
                if (low != null && high != null && (compare(name, low) < 0 || compare(name, high) > 0)) continue
                named(name, kid, depth + 1)?.let { return it }
            }
            return null
        }

        private fun compare(a: ByteArray, b: ByteArray): Int {
            for (i in 0 until minOf(a.size, b.size)) if (a[i] != b[i]) return (a[i].toInt() and 255) - (b[i].toInt() and 255)
            return a.size - b.size
        }

        private fun text(bytes: ByteArray): String {
            fun starts(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
            val text = when {
                starts(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
                starts(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
                starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
                else -> String(bytes, Charsets.ISO_8859_1)
            }
            return text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim()
        }
    }
}

internal data class Ref(val number: Int)

internal data class Name(val value: String)

/** The objects of a PDF: Map, List, Name, ByteArray for strings, Number, Boolean, Ref. */
internal class PdfFile(private val data: ByteBuffer) {

    private class Place(val offset: Int, val container: Int)

    private val places = HashMap<Int, Place>()
    private val containers = HashMap<Int, Map<Int, Any?>>()
    val trailer = HashMap<String, Any?>()

    init {
        val tail = maxOf(0, data.limit() - 2048)
        val end = String(ByteArray(data.limit() - tail) { data.get(tail + it) }, Charsets.ISO_8859_1)
        var next: Int? = Regex("startxref\\s+(\\d+)").findAll(end).last().groupValues[1].toInt()
        val seen = HashSet<Int>()
        while (next != null && seen.add(next)) next = section(next, seen)
    }

    /** Reads one table of object places and returns where the one before it is. The newest are read first and win. */
    private fun section(offset: Int, seen: HashSet<Int>): Int? {
        val lexer = Lexer(data, offset)
        val dict: Map<*, *>
        if (lexer.word("xref")) {
            while (true) {
                val first = lexer.value() as? Int ?: break
                val count = lexer.value() as? Int ?: return null
                for (i in 0 until count) {
                    val at = lexer.value() as? Int
                    lexer.value()
                    val used = lexer.value() == Keyword("n")
                    if (used && at != null) places.putIfAbsent(first + i, Place(at, 0))
                }
            }
            dict = lexer.value() as? Map<*, *> ?: return null
            (dict["XRefStm"] as? Int)?.let { if (seen.add(it)) section(it, seen) }
        } else {
            val (table, bytes) = stream(offset) ?: return null
            dict = table
            val widths = (table["W"] as List<*>).map { it as Int }
            val index = (table["Index"] as? List<*>)?.map { it as Int } ?: listOf(0, table["Size"] as Int)
            var p = 0
            fun field(width: Int, default: Int): Int {
                if (width == 0) return default
                var v = 0
                repeat(width) { v = (v shl 8) or (bytes[p++].toInt() and 255) }
                return v
            }
            for (k in index.indices step 2) {
                for (i in 0 until index[k + 1]) {
                    if (p + widths.sum() > bytes.size) break
                    val type = field(widths[0], 1)
                    val a = field(widths[1], 0)
                    field(widths[2], 0)
                    when (type) {
                        1 -> places.putIfAbsent(index[k] + i, Place(a, 0))
                        2 -> places.putIfAbsent(index[k] + i, Place(0, a))
                    }
                }
            }
        }
        for ((key, value) in dict) trailer.putIfAbsent(key as String, value)
        return dict["Prev"] as? Int
    }

    /** The object itself, following references. */
    fun get(value: Any?): Any? {
        var now = value
        repeat(10) {
            val ref = now as? Ref ?: return now
            val place = places[ref.number] ?: return null
            now = if (place.container == 0) objectAt(place.offset, ref.number) else contained(place.container)[ref.number]
        }
        return null
    }

    private fun objectAt(offset: Int, number: Int): Any? {
        val lexer = Lexer(data, offset)
        if (lexer.value() != number || lexer.value() !is Int || lexer.value() != Keyword("obj")) return null
        return lexer.value()
    }

    private fun contained(container: Int): Map<Int, Any?> = containers.getOrPut(container) {
        val place = places[container]?.takeIf { it.container == 0 } ?: return@getOrPut emptyMap()
        val (dict, bytes) = stream(place.offset) ?: return@getOrPut emptyMap()
        val buffer = ByteBuffer.wrap(bytes)
        val first = get(dict["First"]) as Int
        val head = Lexer(buffer, 0)
        val offsets = List(get(dict["N"]) as Int) { head.value() as Int to head.value() as Int }
        offsets.associate { (number, at) -> number to Lexer(buffer, first + at).value() }
    }

    private fun stream(offset: Int): Pair<Map<*, *>, ByteArray>? {
        val lexer = Lexer(data, offset)
        if (lexer.value() !is Int || lexer.value() !is Int || lexer.value() != Keyword("obj")) return null
        val dict = lexer.value() as? Map<*, *> ?: return null
        if (!lexer.word("stream")) return null
        val start = lexer.afterLine()
        val length = get(dict["Length"]) as? Int ?: return null
        if (length < 0 || start + length > data.limit()) return null
        val raw = ByteArray(length) { data.get(start + it) }
        val filters = when (val f = get(dict["Filter"])) {
            null -> emptyList()
            is List<*> -> f.map(::get)
            else -> listOf(f)
        }
        if (filters.isEmpty()) return dict to raw
        if (filters.singleOrNull() != Name("FlateDecode")) return null
        val parms = get(dict["DecodeParms"]).let { if (it is List<*>) get(it.firstOrNull()) else it } as? Map<*, *>
        return dict to unpredict(inflate(raw), parms)
    }

    private fun inflate(raw: ByteArray): ByteArray {
        val inflater = Inflater()
        try {
            inflater.setInput(raw)
            val out = ByteArrayOutputStream(raw.size * 4)
            val buffer = ByteArray(16 * 1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_STREAM) throw IllegalStateException("too large")
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /** Undoes the PNG filters that make tables smaller. */
    private fun unpredict(bytes: ByteArray, parms: Map<*, *>?): ByteArray {
        if ((get(parms?.get("Predictor")) as? Int ?: 1) < 10) return bytes
        val columns = get(parms?.get("Columns")) as? Int ?: 1
        val rows = bytes.size / (columns + 1)
        val out = ByteArray(rows * columns)
        for (row in 0 until rows) {
            val filter = bytes[row * (columns + 1)].toInt()
            for (i in 0 until columns) {
                val at = row * columns + i
                val left = if (i > 0) out[at - 1].toInt() and 255 else 0
                val up = if (row > 0) out[at - columns].toInt() and 255 else 0
                val corner = if (i > 0 && row > 0) out[at - columns - 1].toInt() and 255 else 0
                val guess = when (filter) {
                    1 -> left
                    2 -> up
                    3 -> (left + up) / 2
                    4 -> {
                        val p = left + up - corner
                        val a = Math.abs(p - left)
                        val b = Math.abs(p - up)
                        val c = Math.abs(p - corner)
                        if (a <= b && a <= c) left else if (b <= c) up else corner
                    }
                    else -> 0
                }
                out[at] = (bytes[row * (columns + 1) + 1 + i] + guess).toByte()
            }
        }
        return out
    }

    private data class Keyword(val word: String)

    private class Lexer(private val data: ByteBuffer, private var at: Int) {

        private fun peek(ahead: Int = 0): Int = if (at + ahead in 0 until data.limit()) data.get(at + ahead).toInt() and 255 else -1

        private fun space() {
            while (true) {
                val c = peek()
                if (c == '%'.code) while (peek() != -1 && peek() != 10 && peek() != 13) at++
                else if (c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32) at++
                else return
            }
        }

        fun word(word: String): Boolean {
            space()
            if (word.indices.any { peek(it) != word[it].code }) return false
            at += word.length
            return true
        }

        /** Where the data of a stream begins. */
        fun afterLine(): Int {
            if (peek() == 13) at++
            if (peek() == 10) at++
            return at
        }

        private fun isRegular(c: Int) = c > 32 && c.toChar() !in "()<>[]{}/%"

        private fun token(): String = buildString { while (isRegular(peek())) append(peek().toChar()).also { at++ } }

        /** The next object, null for "null" and at anything unexpected. */
        fun value(depth: Int = 0): Any? {
            check(depth < 200)
            space()
            val c = peek()
            return when {
                c == '/'.code -> name()
                c == '('.code -> string()
                c == '<'.code && peek(1) == '<'.code -> {
                    at += 2
                    val dict = HashMap<String, Any?>()
                    while (true) {
                        space()
                        if (peek() == '>'.code) break
                        if (peek() != '/'.code) return null
                        val key = name().value
                        dict[key] = value(depth + 1)
                    }
                    at += 2
                    dict
                }
                c == '<'.code -> hex()
                c == '['.code -> {
                    at++
                    val list = ArrayList<Any?>()
                    while (true) {
                        space()
                        if (peek() == ']'.code) break
                        if (peek() == -1) return null
                        val before = at
                        list += value(depth + 1)
                        if (at == before) return null
                    }
                    at++
                    list
                }
                else -> number()
            }
        }

        private fun number(): Any? {
            val token = token()
            val number = token.toIntOrNull() ?: return when (token) {
                "true" -> true
                "false" -> false
                "null", "" -> null
                else -> token.toDoubleOrNull() ?: Keyword(token)
            }
            // "12 0 R" is a reference to object 12.
            val back = at
            space()
            val generation = token()
            space()
            if (number >= 0 && generation.isNotEmpty() && generation.all(Char::isDigit) && peek() == 'R'.code && !isRegular(peek(1))) {
                at++
                return Ref(number)
            }
            at = back
            return number
        }

        private fun name(): Name {
            at++
            val token = token()
            if ('#' !in token) return Name(token)
            return Name(Regex("#([0-9A-Fa-f]{2})").replace(token) { it.groupValues[1].toInt(16).toChar().toString() })
        }

        private fun hex(): ByteArray {
            at++
            val digits = ArrayList<Int>()
            while (peek() != '>'.code && peek() != -1) Character.digit(peek(), 16).also { at++ }.let { if (it >= 0) digits += it }
            at++
            if (digits.size % 2 == 1) digits += 0
            return ByteArray(digits.size / 2) { (digits[it * 2] * 16 + digits[it * 2 + 1]).toByte() }
        }

        private fun string(): ByteArray {
            at++
            val out = ByteArrayOutputStream()
            var open = 1
            while (true) {
                val c = peek()
                at++
                when (c) {
                    -1 -> break
                    '('.code -> open++
                    ')'.code -> if (--open == 0) break
                    '\\'.code -> {
                        val e = peek()
                        at++
                        when (e.toChar()) {
                            'n' -> out.write(10)
                            'r' -> out.write(13)
                            't' -> out.write(9)
                            'b' -> out.write(8)
                            'f' -> out.write(12)
                            '\r' -> if (peek() == 10) at++
                            '\n' -> Unit
                            in '0'..'7' -> {
                                var v = e - '0'.code
                                repeat(2) { if (peek() in '0'.code..'7'.code) v = v * 8 + peek() - '0'.code.also { at++ } }
                                out.write(v)
                            }
                            else -> out.write(e)
                        }
                        continue
                    }
                }
                out.write(c)
            }
            return out.toByteArray()
        }
    }

    private companion object {
        const val MAX_STREAM = 64 * 1024 * 1024
    }
}
