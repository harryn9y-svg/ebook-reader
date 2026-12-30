package com.ann.ebookreader.book

import java.io.InputStream
import java.nio.charset.Charset

/** Text files do not say how they are written. */
internal object TextEncoding {

    /** The encoding and the length of the mark at the start of a file, which few files have. */
    fun byMark(head: ByteArray, size: Int = head.size): Pair<Charset, Int>? {
        fun has(vararg mark: Int) = size >= mark.size && mark.indices.all { head[it] == mark[it].toByte() }
        return when {
            has(0xEF, 0xBB, 0xBF) -> Charsets.UTF_8 to 3
            has(0xFF, 0xFE) -> Charsets.UTF_16LE to 2
            has(0xFE, 0xFF) -> Charsets.UTF_16BE to 2
            else -> null
        }
    }

    /** UTF-16 without a mark: every second byte of simple letters is zero. */
    fun wide(head: ByteArray): Charset? {
        val pairs = head.size / 2
        if (pairs == 0) return null
        val first = (0 until pairs).count { head[it * 2] == ZERO }
        val second = (0 until pairs).count { head[it * 2 + 1] == ZERO }
        return when {
            second * 10 > pairs * 3 && first * 50 <= pairs -> Charsets.UTF_16LE
            first * 10 > pairs * 3 && second * 50 <= pairs -> Charsets.UTF_16BE
            else -> null
        }
    }

    /** Looks through all of a file that has neither. */
    fun of(stream: InputStream): Charset {
        val buffer = ByteArray(64 * 1024)
        var good = 0L
        var bad = 0L
        var missing = 0
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            for (i in 0 until n) {
                val b = buffer[i].toInt() and 0xff
                if (missing > 0) {
                    if (b and 0xC0 == 0x80) {
                        if (--missing == 0) good++
                        continue
                    }
                    bad++
                    missing = 0
                }
                when (b) {
                    in 0..0x7f -> Unit
                    in 0xC2..0xDF -> missing = 1
                    in 0xE0..0xEF -> missing = 2
                    in 0xF0..0xF4 -> missing = 3
                    else -> bad++
                }
            }
        }
        // A few damaged letters do not make it another encoding.
        return if (bad * 10 <= good) Charsets.UTF_8 else OLD
    }

    /** What Windows used for Vietnamese. Almost the same as that for Western Europe. */
    private val OLD: Charset by lazy { runCatching { Charset.forName("windows-1258") }.getOrDefault(Charsets.ISO_8859_1) }

    private const val ZERO: Byte = 0
}
