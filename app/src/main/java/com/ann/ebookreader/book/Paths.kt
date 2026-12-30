package com.ann.ebookreader.book

import java.io.ByteArrayOutputStream

object Paths {

    /** Resolves [href] (percent-encoded, may carry a fragment) against the directory of [base]. */
    fun resolve(base: String, href: String): String {
        val path = decode(href.substringBefore('#').substringBefore('?'))
        val parts = ArrayList<String>()
        if (!path.startsWith("/")) parts += base.split('/').dropLast(1)
        for (part in path.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> parts.removeLastOrNull()
                else -> parts += part
            }
        }
        return parts.joinToString("/")
    }

    // URLDecoder is not usable here: it turns '+' into a space.
    fun decode(s: String): String {
        if ('%' !in s) return s
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val hex = if (s[i] == '%' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (hex != null) {
                out.write(hex)
                i += 3
            } else {
                val end = if (s[i].isHighSurrogate() && i + 1 < s.length) i + 2 else i + 1
                out.write(s.substring(i, end).toByteArray())
                i = end
            }
        }
        return out.toString("UTF-8")
    }

    private fun ArrayList<String>.removeLastOrNull(): String? = if (isEmpty()) null else removeAt(size - 1)
}

/** "trang 2" sorts before "trang 10". */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isAsciiDigit() && b[j].isAsciiDigit()) {
                val x = a.digitsAt(i)
                val y = b.digitsAt(j)
                i += x.length
                j += y.length
                val nx = x.trimStart('0')
                val ny = y.trimStart('0')
                val c = if (nx.length != ny.length) nx.length - ny.length else nx.compareTo(ny)
                if (c != 0) return c
            } else {
                val c = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        val rest = (a.length - i) - (b.length - j)
        return if (rest != 0) rest else a.compareTo(b)
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'

    private fun String.digitsAt(start: Int): String {
        var end = start
        while (end < length && this[end].isAsciiDigit()) end++
        return substring(start, end)
    }
}
