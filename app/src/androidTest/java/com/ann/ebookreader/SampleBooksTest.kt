package com.ann.ebookreader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ann.ebookreader.book.BookError
import com.ann.ebookreader.book.BookException
import com.ann.ebookreader.book.BookFormat
import com.ann.ebookreader.book.BookStore
import com.ann.ebookreader.book.LibraryScanner
import com.ann.ebookreader.book.TextBookParser
import com.ann.ebookreader.pages.ComicPages
import com.ann.ebookreader.pages.PdfPages
import java.io.File
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Imports one real file of every format through the native code. Needs an emulator or a phone. */
@RunWith(AndroidJUnit4::class)
class SampleBooksTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val root = File(context.cacheDir, "test-books")
    private val store = BookStore(root)

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }


    /** They come with the tests, not with the app. */
    private val assets = InstrumentationRegistry.getInstrumentation().context.assets

    private fun samples() = assets.list("samples").orEmpty().toList()
    private fun bytes(name: String) = assets.open("samples/$name").use { it.readBytes() }

    @Test
    fun opensEveryFormat() {
        val byExtension = samples().associate { name ->
            val book = store.prepare(store.add(name) { assets.open("samples/$name") })
            when {
                book.format == BookFormat.PDF -> PdfPages(book.source).use { pages ->
                    assertEquals(20, pages.ratios.size)
                    assertNotNull(pages.render(19, 500))
                }
                book.hasPages -> book.openFiles().let { ComicPages(it, book.pageNames(it)) }.use { pages ->
                    assertEquals(name, 12, pages.ratios.size)
                    // The sample converted to MOBI has its borders cropped.
                    assertEquals(name, if (book.format == BookFormat.KINDLE) 1.29f else 1.5f, pages.ratios[9], 0.01f)
                    assertNotNull(name, pages.render(9, 500))
                }
                else -> book.openFiles().use { files ->
                    val text = TextBookParser.parse(files)
                    assertTrue(name, text.chapters.size >= 6)
                    assertTrue(name, text.toc.size >= 6)
                    assertEquals(name, "Người Kể Chuyện", text.author)
                }
            }
            assertEquals(name, name.startsWith("Truyen") || name.startsWith("Manga") || name.startsWith("PDF"), book.hasPages)
            name.substringAfterLast('.') to book.format
        }
        assertEquals(setOf("epub", "azw3", "mobi", "prc", "cbz", "cbr", "7z", "pdf"), byExtension.keys)
    }

    @Test
    fun scannedBooksOpenWhereTheyAre() {
        val folder = File(context.cacheDir, "test-phone").apply { mkdirs() }
        try {
            samples().forEach { name -> File(folder, name).writeBytes(bytes(name)) }
            // The MOBI and the PRC sample are the same file.
            assertEquals(samples().size - 1, LibraryScanner(store).scan(folder).added)
            for (book in store.list()) {
                val ready = store.prepare(book)
                assertEquals(folder.canonicalPath, ready.source.canonicalFile.parent)
                assertTrue(book.title, ready.format == BookFormat.PDF || ready.openFiles().use { it.names.isNotEmpty() })
            }
            assertEquals(samples().size, folder.list()?.size)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun addingTwiceKeepsOneCopy() {
        val name = samples().first { it.endsWith("mobi") }
        val a = store.add(name) { bytes(name).inputStream() }
        val b = store.add("tên khác.mobi") { bytes(name).inputStream() }
        assertEquals(a.id, b.id)
        assertEquals(1, store.list().size)
    }

    @Test
    fun damagedFilesAreReportedNotFatal() {
        val random = Random(1)
        for (name in samples().filterNot { it.endsWith("epub") }) {
            val original = bytes(name)
            repeat(15) {
                val damaged = original.copyOf(if (it % 3 == 0) original.size / 2 else original.size)
                repeat(20) { damaged[random.nextInt(100, damaged.size)] = random.nextInt().toByte() }
                try {
                    store.remove(store.add(name) { damaged.inputStream() })
                } catch (_: BookException) {
                    // Expected for most of them.
                }
            }
        }
        val e = assertThrows(BookException::class.java) { store.add("a.epub") { "không phải sách".byteInputStream() } }
        assertEquals(BookError.UNSUPPORTED, e.error)
        assertTrue("unfinished imports are cleaned up", root.list().orEmpty().none { it.startsWith(".import") })
    }
}
