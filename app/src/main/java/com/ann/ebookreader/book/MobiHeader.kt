package com.ann.ebookreader.book

import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.Charset

/** What a Kindle book says about itself in its first record, read without unpacking the book. */
object MobiHeader {

    class Info(
        val title: String? = null,
        val author: String? = null,
        /** Nearly nothing but pictures. */
        val isComic: Boolean = false,
        internal val coverRecord: Int? = null,
    )

    private const val EXTH_AUTHOR = 100
    private const val EXTH_COVER = 201
    private const val EXTH_TITLE = 503
    private const val NONE = -1
    private const val COMIC_PICTURES = 10
    private const val COMIC_TEXT_PER_PICTURE = 2000L
    private const val MAX_RECORD = 256 * 1024
    private const val MAX_COVER = 16 * 1024 * 1024

    /** Throws [BookException] for books with DRM; anything odd only means less information. */
    fun read(file: File): Info {
        val (record, count) = Phone.open(file).use { it.channel.record(0, MAX_RECORD) to it.channel.recordCount() }
        val b = ByteBuffer.wrap(record)
        if (record.size < 16) return Info()
        if (b.getShort(12).toInt() != 0) throw BookException(BookError.DRM)
        return runCatching { mobi(record, b, count) }.getOrDefault(Info())
    }

    /** The cover as a picture file, or null when the book does not name one. */
    fun cover(file: File): ByteArray? {
        val record = read(file).coverRecord ?: return null
        return Phone.open(file).use { it.channel.record(record, MAX_COVER) }
    }

    private fun FileChannel.recordCount(): Int {
        if (size() < 100) throw BookException(BookError.CORRUPT)
        return ByteBuffer.wrap(bytes(76, 2)).getShort().toInt() and 0xffff
    }

    private fun FileChannel.record(index: Int, max: Int): ByteArray {
        val count = recordCount()
        if (index >= count) throw BookException(BookError.CORRUPT)
        fun start(i: Int): Long = ByteBuffer.wrap(bytes(78 + 8L * i, 4)).getInt().toLong()
        val start = start(index)
        val end = if (index + 1 < count) start(index + 1) else size()
        if (start !in 78 until size() || end <= start) throw BookException(BookError.CORRUPT)
        return bytes(start, minOf(end - start, size() - start, max.toLong()).toInt())
    }

    private fun mobi(record: ByteArray, b: ByteBuffer, records: Int): Info {
        if (String(record, 16, 4, Charsets.ISO_8859_1) != "MOBI") return Info()
        val charset = if (b.getInt(28) == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
        fun text(offset: Int, length: Int) = String(record, offset, length, charset).trim().ifEmpty { null }

        var title = text(b.getInt(84), b.getInt(88))
        val authors = ArrayList<String>()
        val firstPicture = b.getInt(108).takeIf { it in 1 until records }
        val pictures = if (firstPicture == null) 0 else records - firstPicture
        val textLength = b.getInt(4).toLong() and 0xffffffffL
        var cover: Int? = null
        if (b.getInt(128) and 0x40 != 0) {
            val exth = 16 + b.getInt(20)
            var at = exth + 12
            repeat(b.getInt(exth + 8).coerceAtMost(1000)) {
                val length = b.getInt(at + 4)
                if (length < 8) return@repeat
                when (b.getInt(at)) {
                    EXTH_AUTHOR -> text(at + 8, length - 8)?.let(authors::add)
                    EXTH_COVER -> cover = b.getInt(at + 8).takeIf { it != NONE }
                    EXTH_TITLE -> title = text(at + 8, length - 8) ?: title
                }
                at += length
            }
        }
        val isComic = pictures >= COMIC_PICTURES && textLength < pictures * COMIC_TEXT_PER_PICTURE
        return Info(
            title = title,
            author = authors.joinToString(", ").ifEmpty { null },
            isComic = isComic,
            // The first page is the cover of a comic that names none.
            coverRecord = (cover ?: if (isComic) 0 else null)?.let { offset -> firstPicture?.plus(offset) },
        )
    }
}
