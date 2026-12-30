package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Properties

class BookIndexTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val root by lazy { File(folder.root, "books") }
    private val index by lazy { File(folder.root, "books.index") }

    @Before
    fun books() {
        book("a", "Tập 10", "author" to "Nguyễn Văn A", "path" to "/storage/emulated/0/Sách\tlạ/10.epub")
        book("b", "Tập 2", "layout" to "pages", "entry" to "trong/2.epub", "path" to "/storage/emulated/0/a.zip")
        book("c", "Đường mây", "format" to "PDF", "print" to "f00")
    }

    private fun book(id: String, title: String, vararg more: Pair<String, String>) {
        val meta = Properties().apply { putAll(mapOf("title" to title, "format" to "EPUB", "added" to "5") + more) }
        File(root, id).mkdirs()
        File(root, "$id/meta.properties").writer().use { meta.store(it, null) }
    }

    @Test
    fun `books come out of the index as from their own files`() {
        val first = BookStore(root).list()
        assertEquals(listOf("Tập 2", "Tập 10", "Đường mây"), first.map { it.title })
        assertTrue(index.isFile)
        // Proves that the files of the books are not needed.
        root.walk().filter { it.name == "meta.properties" }.forEach { it.delete() }
        assertEquals(first, BookStore(root).list())
    }

    @Test
    fun `a book that is not in the index yet is found`() {
        BookStore(root).list()
        book("d", "Mới")
        assertEquals(4, BookStore(root).list().size)
        assertEquals(4, BookStore(root).list().size)
    }

    @Test
    fun `there is no index while a book changes`() {
        val store = BookStore(root)
        val book = store.list().first { it.id == "a" }
        store.setAside(book)
        assertFalse(index.exists())
        assertEquals(2, BookStore(root).list().size)
        store.putBack()
        assertEquals(3, store.list().size)
        store.remove(book)
        assertFalse(index.exists())
        assertEquals(2, store.list().size)
        assertEquals(2, BookStore(root).list().size)
    }

    @Test
    fun `a damaged index does no harm`() {
        val books = BookStore(root).list()
        val whole = index.readText()
        for (size in listOf(0, 1, 5, whole.length / 2, whole.length - 3)) {
            index.writeText(whole.take(size))
            assertEquals(books, BookStore(root).list())
        }
        index.writeText("0\n" + whole.substringAfter('\n').replace("Tập", "Sai"))
        assertEquals(books, BookStore(root).list())
    }
}
