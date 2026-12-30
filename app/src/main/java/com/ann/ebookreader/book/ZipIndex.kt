package com.ann.ebookreader.book

import java.io.EOFException
import java.io.FileInputStream
import java.io.InputStream
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.charset.CharacterCodingException
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipException

/**
 * Reads a ZIP file that is open already. Java's own ZipFile wants a path, which is of no use for files that
 * Android opens for the app. Entries may be read by several threads at once.
 */
internal class ZipIndex(private val file: FileInputStream) : AutoCloseable {

    class Entry(val size: Long, val packedSize: Long, val method: Int, val at: Long)

    private val channel: FileChannel = file.channel

    /** By name, in the order of the file. */
    val entries: Map<String, Entry> = read()

    fun open(entry: Entry): InputStream {
        val header = part(entry.at, LOCAL_SIZE)
        if (header.getInt(0) != LOCAL) throw ZipException("no entry")
        // The extra bytes may differ from those in the list of entries.
        val start = entry.at + LOCAL_SIZE + header.short(26) + header.short(28)
        val packed = Part(start, start + entry.packedSize)
        return when (entry.method) {
            STORED -> packed
            // Some versions of zlib ask for one byte more at the end.
            DEFLATED -> Unpacked(SequenceInputStream(packed, ByteArray(1).inputStream()), Inflater(true))
            else -> throw ZipException("method ${entry.method}")
        }
    }

    override fun close() = file.close()

    private fun read(): Map<String, Entry> {
        val length = channel.size()
        val tailSize = minOf(length, (END_SIZE + MAX_COMMENT).toLong()).toInt()
        val tail = part(length - tailSize, tailSize)
        val end = (tailSize - END_SIZE downTo 0).firstOrNull { tail.getInt(it) == END } ?: throw ZipException("no end")
        var size = tail.int(end + 12)
        var at = tail.int(end + 16)
        var endsAt = length - tailSize + end
        if (at == MAX_INT || size == MAX_INT || tail.short(end + 10) == 0xffff) {
            val pointer = endsAt - LONG_POINTER_SIZE
            if (pointer >= 0) {
                val found = part(pointer, LONG_POINTER_SIZE)
                if (found.getInt(0) == LONG_POINTER) {
                    val long = part(found.getLong(8), LONG_END_SIZE)
                    if (long.getInt(0) != LONG_END) throw ZipException("no long end")
                    endsAt = found.getLong(8)
                    size = long.getLong(40)
                    at = long.getLong(48)
                }
            }
        }
        // Something may have been put before the archive, which moves everything in it.
        val moved = endsAt - size - at
        if (size !in 0..MAX_LIST || at < 0 || moved < 0) throw ZipException("no list")
        val list = part(at + moved, size.toInt())

        val names = ArrayList<ByteArray>()
        val found = ArrayList<Entry>()
        var i = 0
        while (i + CENTRAL_SIZE <= list.limit() && list.getInt(i) == CENTRAL) {
            if (list.short(i + 8) and 1 != 0) throw ZipException("encrypted")
            val nameSize = list.short(i + 28)
            val extraSize = list.short(i + 30)
            val name = ByteArray(nameSize)
            val extra = i + CENTRAL_SIZE + nameSize
            val next = extra + extraSize + list.short(i + 32)
            if (next > list.limit()) throw ZipException("cut off")
            list.position(i + CENTRAL_SIZE)
            list.get(name)
            var packed = list.int(i + 20)
            var full = list.int(i + 24)
            var start = list.int(i + 42)
            // Sizes that need more than 32 bits stand in an extra field, only those and in this order.
            var e = extra
            while (e + 4 <= extra + extraSize) {
                val fieldEnd = e + 4 + list.short(e + 2)
                if (list.short(e) == LONG_SIZES && fieldEnd <= extra + extraSize) {
                    var v = e + 4
                    fun long(old: Long) = if (old == MAX_INT && v + 8 <= fieldEnd) list.getLong(v).also { v += 8 } else old
                    full = long(full)
                    packed = long(packed)
                    start = long(start)
                }
                e = fieldEnd
            }
            if (packed < 0 || start < 0) throw ZipException("bad entry")
            names += name
            found += Entry(full, packed, list.short(i + 10), start + moved)
            i = next
        }
        // Names written by an old program in some other way: every byte becomes a letter, as pages are in order by their numbers.
        val texts = try {
            val decoder = Charsets.UTF_8.newDecoder()
            names.map { decoder.decode(ByteBuffer.wrap(it)).toString() }
        } catch (_: CharacterCodingException) {
            names.map { String(it, Charsets.ISO_8859_1) }
        }
        return texts.zip(found).toMap(LinkedHashMap())
    }

    private fun part(at: Long, size: Int): ByteBuffer = try {
        ByteBuffer.wrap(channel.bytes(at, size)).order(ByteOrder.LITTLE_ENDIAN)
    } catch (_: EOFException) {
        throw ZipException("cut off")
    } catch (_: IllegalArgumentException) {
        throw ZipException("cut off")
    }

    private fun ByteBuffer.short(at: Int) = getShort(at).toInt() and 0xffff
    private fun ByteBuffer.int(at: Int) = getInt(at).toLong() and MAX_INT

    private inner class Part(private var at: Long, private val end: Long) : InputStream() {
        private val one = ByteArray(1)

        override fun read(): Int = if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (at >= end) return -1
            val n = channel.read(ByteBuffer.wrap(b, off, minOf(len.toLong(), end - at).toInt()), at)
            if (n < 0) throw EOFException()
            at += n
            return n
        }

        override fun skip(n: Long): Long = n.coerceIn(0, end - at).also { at += it }

        override fun available(): Int = minOf(end - at, Int.MAX_VALUE.toLong()).toInt()
    }

    /** Java ends only an inflater that it made itself. */
    private class Unpacked(input: InputStream, inflater: Inflater) : InflaterInputStream(input, inflater, BUFFER) {
        private var isOpen = true

        override fun close() {
            super.close()
            if (isOpen) inf.end()
            isOpen = false
        }
    }

    private companion object {
        const val LOCAL = 0x04034b50
        const val CENTRAL = 0x02014b50
        const val END = 0x06054b50
        const val LONG_END = 0x06064b50
        const val LONG_POINTER = 0x07064b50
        const val LOCAL_SIZE = 30
        const val CENTRAL_SIZE = 46
        const val END_SIZE = 22
        const val LONG_END_SIZE = 56
        const val LONG_POINTER_SIZE = 20
        const val MAX_COMMENT = 0xffff
        const val MAX_INT = 0xffffffffL
        const val MAX_LIST = 64 * 1024 * 1024L
        const val LONG_SIZES = 1
        const val STORED = 0
        const val DEFLATED = 8
        const val BUFFER = 16 * 1024
    }
}
