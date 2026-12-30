package com.ann.ebookreader.book

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchivesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val phone by lazy { folder.newFolder("phone") }
    private val store by lazy { BookStore(File(folder.root, "books")) }
    private val scanner by lazy { LibraryScanner(store) }

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
        }
    }.toByteArray()

    private fun comic(name: String) = zip(*(1..6).map { "$it.jpg" to "$name $it".toByteArray() }.toTypedArray())

    private fun epub(title: String, author: String) = zip(
        "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="b.opf"/></rootfiles></container>""".toByteArray(),
        "b.opf" to (
            """<package xmlns:dc="d"><metadata><dc:title>$title</dc:title><dc:creator>$author</dc:creator></metadata>
            <manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/></spine></package>"""
            ).toByteArray(),
        "a.xhtml" to "<html><body><p>Chữ</p></body></html>".toByteArray(),
    )

    private fun file(name: String, bytes: ByteArray) = File(phone, name).apply { writeBytes(bytes) }

    @Test
    fun picturesAreAComicAndBooksAreBooks() {
        val pages = (1..30).map { "Tập 1/$it.jpg" }
        assertEquals(emptyList<String>(), Archives.books(pages))
        assertEquals("a note added to a comic", emptyList<String>(), Archives.books(pages + "giới thiệu.pdf"))
        assertEquals(listOf("a/2.epub", "a/10.EPUB"), Archives.books(listOf("a/10.EPUB", "a/2.epub", "bìa.jpg", "đọc.txt", "__MACOSX/a/2.epub", ".x.pdf")))
        assertEquals(emptyList<String>(), Archives.books(listOf("a.txt", "b.zip")))
    }

    @Test
    fun aZipOfPicturesIsAComicAndOtherZipsAreLeftOut() {
        file("truyện.zip", comic("a"))
        file("tài liệu.zip", zip("a.docx" to ByteArray(9)))
        assertEquals(LibraryScanner.Result(added = 1, skipped = 0, removed = 0), scanner.scan(phone))
        val book = store.prepare(store.list().single())
        assertEquals("truyện", book.title)
        assertTrue(book.isComic && book.isReady)
        assertEquals(6, book.openFiles().use(book::pageNames).size)
    }

    @Test
    fun booksInAZipAreInTheLibraryAndTakenOutWhenOpened() {
        val archive = file("sách.zip", zip("x/a.epub" to epub("Một", "An"), "x/b.epub" to epub("Hai", "Bình"), "c.cbz" to comic("c"), "hỏng.epub" to ByteArray(5)))
        assertEquals(3, scanner.scan(phone).added)
        assertEquals("nothing new", 0, scanner.scan(phone).added)
        assertEquals(listOf("c" to null, "Hai" to "Bình", "Một" to "An"), store.list().map { it.title to it.author })
        assertTrue(store.list().all { it.file == archive && it.holder == archive && !it.isReady && it.dir.list()!!.size == 1 })

        for (book in store.list()) {
            val ready = store.prepare(book)
            assertEquals(book.id, ready.id)
            assertTrue(ready.isReady && ready.openFiles().use { it.names.isNotEmpty() })
            assertEquals(book.format == BookFormat.ZIP_COMIC, ready.hasPages)
        }
        assertEquals("nothing is left of the unpacking", emptyList<String>(), File(folder.root, "books").list()!!.filter { it.startsWith(".") })
        archive.delete()
        assertEquals(BookError.MISSING, assertThrows(BookException::class.java) { store.prepare(store.list()[0]) }.error)
        assertEquals(3, scanner.scan(phone).removed)
    }

    @Test
    fun theFormatInAnArchiveIsFoundWhenTheBookIsOpened() {
        // Named as a RAR.
        file("a.zip", zip("tập 1.cbr" to comic("1"), "tập 2.cbr" to comic("2")))
        scanner.scan(phone)
        assertEquals(listOf(BookFormat.RAR_COMIC, BookFormat.RAR_COMIC), store.list().map { it.format })
        store.prepare(store.list()[0])
        assertEquals(listOf(BookFormat.ZIP_COMIC, BookFormat.RAR_COMIC), store.list().map { it.format })
    }

    @Test
    fun booksLeaveWithTheArchiveTheyWereIn() {
        val archive = file("a.zip", zip("a.epub" to epub("Một", "An"), "b.epub" to epub("Hai", "An")))
        scanner.scan(phone)
        archive.writeBytes(zip("b.epub" to epub("Hai", "An"), "c.epub" to epub("Ba", "An"), "d.epub" to epub("Bốn", "An")))
        scanner.scan(phone)
        assertEquals(listOf("Ba", "Bốn", "Hai"), store.list().map { it.title }.sorted())
    }

    @Test
    fun aPickedZipAddsAllItsBooks() {
        val archive = file("a.zip", zip("a.epub" to epub("Một", "An"), "b.epub" to epub("Hai", "An")))
        store.addAt(archive)
        assertEquals(2, store.list().size)
        assertTrue(store.list().all { it.file == archive })
        store.addAt(archive)
        assertEquals(2, store.list().size)
        assertEquals(BookError.EMPTY, assertThrows(BookException::class.java) { store.addAt(file("b.zip", zip("a.txt" to ByteArray(3)))) }.error)
    }

    @Test
    fun aZipThatIsNotOnThePhoneIsCopiedBookByBook() {
        val bytes = zip("a.epub" to epub("Một", "An"), "b.cbz" to comic("b"))
        store.add("từ mạng.zip") { bytes.inputStream() }
        assertEquals(listOf("b", "Một"), store.list().map { it.title })
        assertTrue(store.list().all { it.file == null && it.source.isFile })
        // The same book found on the phone later stays one.
        file("Một.epub", epub("Một", "An"))
        file("a.zip", bytes)
        scanner.scan(phone)
        assertEquals(1, store.list().count { it.title == "Một" })
        assertFalse(File(folder.root, "books").list()!!.any { it.startsWith(".") })
    }
}
