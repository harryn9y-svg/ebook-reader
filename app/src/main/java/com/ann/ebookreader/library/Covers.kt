package com.ann.ebookreader.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.ann.ebookreader.MemoryPressure
import com.ann.ebookreader.book.BookFormat
import com.ann.ebookreader.book.Fb2
import com.ann.ebookreader.book.MobiHeader
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.book.TextBookParser
import com.ann.ebookreader.pages.ComicPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** Small pictures of the covers, made once for each book when it first comes on screen. */
class Covers {

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Two at a time: a large library must not fill the memory with pages being decoded. */
    private val turns = Semaphore(2)

    private val letGo = { release() }

    init {
        MemoryPressure.add(letGo)
    }

    /** Covers are read again within moments when the library comes back. */
    fun release() = cache.evictAll()

    fun close() = MemoryPressure.remove(letGo)

    /** [wide] is for the covers of collections, which are shown larger. */
    fun cached(book: StoredBook, wide: Boolean = false): Bitmap? = cache.get(key(book, wide))

    private fun key(book: StoredBook, wide: Boolean) = if (wide) book.id + WIDE_FILE else book.id

    /** Null when the book has no cover, or none that can be had without unpacking it. */
    suspend fun load(book: StoredBook, wide: Boolean = false): Bitmap? = cached(book, wide) ?: turns.withPermit {
        withContext(Dispatchers.IO) {
            val file = File(book.dir, if (wide) WIDE_FILE else FILE)
            // An empty file says that there is no cover, so it is not looked for again.
            if (!file.exists()) make(book, file, if (wide) WIDE else WIDTH)
            if (file.length() == 0L) null else BitmapFactory.decodeFile(file.path)?.also { cache.put(key(book, wide), it) }
        }
    }

    /** A sharp one for a whole screen. Not kept. */
    suspend fun large(book: StoredBook): Bitmap? = turns.withPermit {
        withContext(Dispatchers.IO) {
            try {
                draw(book, LARGE)
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
    }

    private fun make(book: StoredBook, file: File, width: Int) {
        // Tried again when it can be read.
        if (Phone.isClosed(book.source)) return
        // Not there yet, but it will be once the book has been opened.
        if (!book.isReady && (book.entry != null || (book.format != BookFormat.KINDLE && book.format != BookFormat.FB2))) return
        val picture = try {
            draw(book, width)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            return
        }
        val temp = File(file.path + ".new")
        runCatching {
            temp.outputStream().use { out -> picture?.let { small(it, width).compress(Bitmap.CompressFormat.JPEG, 85, out) } }
            temp.renameTo(file)
        }
    }

    private fun draw(book: StoredBook, width: Int): Bitmap? = when (book.format) {
        BookFormat.PDF -> firstPage(book.source, width)
        BookFormat.ZIP_COMIC, BookFormat.RAR_COMIC, BookFormat.SEVEN_COMIC -> book.openFiles().use { files ->
            book.pageNames(files).firstOrNull()?.let { name -> decode(width) { files.open(name) } }
        }
        BookFormat.EPUB, BookFormat.KINDLE, BookFormat.FB2, BookFormat.DOCX, BookFormat.TXT ->
            if (book.format.isUnpacked && !book.content.isDirectory) {
                val bytes = if (book.format == BookFormat.FB2) Fb2.cover(book.source) else MobiHeader.cover(book.source)
                bytes?.let { decode(width, it::inputStream) }
            } else {
                book.openFiles().use { files ->
                    val path = TextBookParser.cover(files) ?: if (book.hasPages) book.pageNames(files).firstOrNull() else null
                    path?.let { decode(width) { files.open(path) } }
                }
            }
    }

    /** Never holds the whole file: a scanned page can take many megabytes. */
    private fun decode(width: Int, open: () -> InputStream?): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        options.inSampleSize = ComicPages.sampleSize(options.outWidth, options.outHeight, width)
        options.inJustDecodeBounds = false
        return open()?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun firstPage(file: File, width: Int): Bitmap = Phone.open(file).use { ParcelFileDescriptor.dup(it.fd) }.use { fd ->
        PdfRenderer(fd).use { pdf ->
            pdf.openPage(0).use { page ->
                val height = (width.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceIn(1, width * 4)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    /** The top of a strip that is much taller than a cover. */
    private fun small(picture: Bitmap, most: Int): Bitmap {
        // Making the wide one larger than it is would only take space.
        val width = if (most == WIDE) picture.width.coerceIn(WIDTH, WIDE) else most
        val height = minOf(picture.height, picture.width * 8 / 5).coerceAtLeast(1)
        val top = if (height < picture.height) Bitmap.createBitmap(picture, 0, 0, picture.width, height) else picture
        return Bitmap.createScaledBitmap(top, width, (width.toFloat() * top.height / top.width).toInt().coerceAtLeast(1), true)
    }

    private companion object {
        const val FILE = "cover.jpg"
        const val WIDTH = 300
        const val WIDE_FILE = "cover-wide.jpg"
        const val WIDE = 480
        const val LARGE = 600
        const val CACHE_BYTES = 12 * 1024 * 1024
    }
}
