package com.ann.ebookreader.book

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

/**
 * Pixel size of an image, read from its header only. The reader reserves the right space before
 * an image is decoded, so the page never shifts when it appears.
 */
object ImageSize {

    class Size(val width: Int, val height: Int)

    fun read(stream: InputStream): Size? = try {
        parse(DataInputStream(stream.buffered()))
    } catch (_: EOFException) {
        null
    }

    private fun parse(s: DataInputStream): Size? {
        val a = s.readUnsignedShort()
        return when (a) {
            0xFFD8 -> jpeg(s)
            0x8950 -> { // PNG: signature (8), IHDR length and name (8)
                s.skipFully(14)
                Size(s.readInt(), s.readInt())
            }
            0x4749 -> { // GIF
                s.skipFully(4)
                Size(s.le(2), s.le(2))
            }
            0x424D -> { // BMP
                s.skipFully(16)
                Size(s.le(4), Math.abs(s.le(4)))
            }
            0x5249 -> webp(s)
            else -> null
        }?.takeIf { it.width > 0 && it.height > 0 }
    }

    private fun jpeg(s: DataInputStream): Size? {
        var rotated = false
        while (true) {
            var marker = s.readUnsignedByte()
            while (marker != 0xFF) marker = s.readUnsignedByte()
            while (marker == 0xFF) marker = s.readUnsignedByte()
            if (marker == 0xD9 || marker == 0xDA) return null
            if (marker == 0x01 || marker in 0xD0..0xD8) continue
            val length = s.readUnsignedShort() - 2
            if (length < 0) return null
            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                s.readUnsignedByte()
                val height = s.readUnsignedShort()
                val width = s.readUnsignedShort()
                return if (rotated) Size(height, width) else Size(width, height)
            }
            if (marker == 0xE1 && length in 14..65533) {
                val exif = ByteArray(length).also(s::readFully)
                rotated = rotated || exifRotated(exif)
            } else {
                s.skipFully(length)
            }
        }
    }

    /** Browsers apply the EXIF orientation; values 5 to 8 swap width and height. */
    private fun exifRotated(d: ByteArray): Boolean {
        if (String(d, 0, 4, Charsets.ISO_8859_1) != "Exif") return false
        val base = 6
        val little = d[base] == 'I'.code.toByte()
        fun u8(i: Int) = d.getOrNull(base + i)?.toInt()?.and(0xFF) ?: 0
        fun u16(i: Int) = if (little) u8(i) or (u8(i + 1) shl 8) else (u8(i) shl 8) or u8(i + 1)
        fun u32(i: Int) = if (little) u16(i) or (u16(i + 2) shl 16) else (u16(i) shl 16) or u16(i + 2)
        val ifd = u32(4)
        if (ifd < 8 || ifd > d.size) return false
        for (n in 0 until u16(ifd)) {
            val entry = ifd + 2 + n * 12
            if (entry + 12 > d.size) return false
            if (u16(entry) == 0x0112) return u16(entry + 8) in 5..8
        }
        return false
    }

    private fun webp(s: DataInputStream): Size? {
        s.skipFully(10)
        val chunk = ByteArray(4).also(s::readFully).toString(Charsets.ISO_8859_1)
        s.skipFully(4)
        return when (chunk) {
            "VP8X" -> {
                s.skipFully(4)
                Size(s.le(3) + 1, s.le(3) + 1)
            }
            "VP8L" -> {
                s.skipFully(1)
                val bits = s.le(4)
                Size((bits and 0x3FFF) + 1, (bits shr 14 and 0x3FFF) + 1)
            }
            "VP8 " -> {
                s.skipFully(6)
                Size(s.le(2) and 0x3FFF, s.le(2) and 0x3FFF)
            }
            else -> null
        }
    }

    private fun DataInputStream.le(bytes: Int): Int {
        var v = 0
        for (i in 0 until bytes) v = v or (readUnsignedByte() shl (8 * i))
        return v
    }

    private fun DataInputStream.skipFully(n: Int) {
        var left = n
        while (left > 0) {
            val skipped = skipBytes(left)
            if (skipped <= 0) {
                readByte()
                left--
            } else {
                left -= skipped
            }
        }
    }
}
