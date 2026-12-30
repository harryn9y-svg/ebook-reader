package com.ann.ebookreader.fonts

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** What a TrueType or OpenType file says about itself. */
data class FontInfo(
    val family: String,
    /** Lightest and boldest weight; the same unless the weight can be varied. */
    val weights: IntRange,
    val italic: Boolean,
    /** Has every letter of Vietnamese with its marks. */
    val vietnamese: Boolean,
) {
    companion object {

        /** Null when [file] is not a font, or one without a name, an outline or a list of its letters. */
        fun read(file: File): FontInfo? = try {
            RandomAccessFile(file, "r").use(::read)
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // Offsets in damaged files lead anywhere.
            null
        }

        private const val TRUE_TYPE = 0x00010000
        private const val APPLE_TRUE_TYPE = 0x74727565
        private const val OPEN_TYPE = 0x4F54544F
        private const val MAX_TABLE = 4 * 1024 * 1024

        private fun read(file: RandomAccessFile): FontInfo? {
            if (file.readInt() !in listOf(TRUE_TYPE, APPLE_TRUE_TYPE, OPEN_TYPE)) return null
            val count = file.readUnsignedShort()
            file.skipBytes(6)
            val tables = HashMap<String, Pair<Long, Int>>()
            repeat(count) {
                val tag = ByteArray(4).also(file::readFully).toString(Charsets.ISO_8859_1)
                file.skipBytes(4)
                tables[tag] = (file.readInt().toLong() and 0xFFFFFFFF) to file.readInt()
            }
            fun table(tag: String): ByteBuffer? {
                val (offset, length) = tables[tag] ?: return null
                if (length !in 0..MAX_TABLE) throw IOException(tag)
                if (offset + length > file.length()) throw EOFException(tag)
                file.seek(offset)
                return ByteBuffer.wrap(ByteArray(length).also(file::readFully))
            }
            if (tables.keys.none { it in OUTLINES }) return null
            val family = table("name")?.let(::familyName) ?: return null
            val letters = table("cmap")?.let(::Letters) ?: return null
            val style = table("OS/2")
            val weight = style?.short(4)?.takeIf { it in 1..1000 } ?: 400
            return FontInfo(
                family = family,
                weights = table("fvar")?.let(::weightAxis) ?: weight..weight,
                italic = style != null && style.short(62) and 1 != 0,
                vietnamese = VIETNAMESE.all { it.code in letters },
            )
        }

        private val OUTLINES = setOf("glyf", "CFF ", "CFF2")

        /** The name shared by all styles when there is one, in English when there is a choice. */
        private fun familyName(name: ByteBuffer): String? {
            val texts = name.short(4)
            return (0 until name.short(2)).mapNotNull { i ->
                val at = 6 + 12 * i
                val platform = name.short(at)
                val id = name.short(at + 6)
                if (id != SHARED_FAMILY && id != FAMILY) return@mapNotNull null
                val charset = if (platform == 1) Charsets.ISO_8859_1 else Charsets.UTF_16BE
                val text = String(name.array(), texts + name.short(at + 10), name.short(at + 8), charset).trim()
                val english = platform == 1 || name.short(at + 4) == ENGLISH
                Triple(text, id == SHARED_FAMILY, english && platform != 1)
            }.filter { it.first.isNotEmpty() }
                .maxWithOrNull(compareBy({ it.second }, { it.third }))
                ?.first
        }

        private const val FAMILY = 1
        private const val SHARED_FAMILY = 16
        private const val ENGLISH = 0x409

        private fun weightAxis(axes: ByteBuffer): IntRange? {
            val start = axes.short(4)
            val size = axes.short(10)
            return (0 until axes.short(8)).map { start + it * size }
                .firstOrNull { axes.getInt(it) == WEIGHT }
                // Numbers with 16 bits behind the point.
                ?.let { (axes.getInt(it + 4) shr 16)..(axes.getInt(it + 12) shr 16) }
        }

        private const val WEIGHT = 0x77676874

        private val VIETNAMESE: String = buildString {
            append(('a'..'z').joinToString(""))
            append(('A'..'Z').joinToString(""))
            val small = "àáâãèéêìíòóôõùúýăđĩũơư"
            append(small, small.uppercase())
            append(('\u1EA0'..'\u1EF9').joinToString(""))
        }
    }

    /** The letters a font has, looked up in its table without unpacking it. */
    private class Letters(private val cmap: ByteBuffer) {
        private val tables = (0 until cmap.short(2)).map { cmap.getInt(4 + 8 * it + 4) }
        private val wide = tables.firstOrNull { cmap.short(it) == 12 }
        private val narrow = tables.firstOrNull { cmap.short(it) == 4 }

        operator fun contains(code: Int): Boolean = wide?.let { inGroups(it, code) } ?: narrow?.let { inSegments(it, code) } ?: false

        private fun inGroups(table: Int, code: Int): Boolean = (0 until cmap.getInt(table + 12)).any {
            val group = table + 16 + 12 * it
            code >= cmap.getInt(group) && code <= cmap.getInt(group + 4)
        }

        private fun inSegments(table: Int, code: Int): Boolean {
            val size = cmap.short(table + 6)
            val ends = table + 14
            val at = (0 until size step 2).firstOrNull { cmap.short(ends + it) >= code } ?: return false
            val start = cmap.short(ends + size + 2 + at)
            if (start > code) return false
            val delta = cmap.short(ends + 2 * size + 2 + at)
            val offsetAt = ends + 3 * size + 2 + at
            val offset = cmap.short(offsetAt)
            val glyph = if (offset == 0) code else cmap.short(offsetAt + offset + 2 * (code - start))
            return glyph != 0 && (glyph + delta) and 0xFFFF != 0
        }
    }
}

private fun ByteBuffer.short(at: Int) = getShort(at).toInt() and 0xFFFF
