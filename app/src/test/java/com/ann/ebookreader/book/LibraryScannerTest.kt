package com.ann.ebookreader.book

import com.ann.ebookreader.library.BookNames
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryScannerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val phone by lazy { folder.newFolder("phone") }
    private val store by lazy { BookStore(File(folder.root, "books")) }
    private val scanner by lazy { LibraryScanner(store) }

    private fun comic(path: String, pages: Int = 6) = File(phone, path).apply {
        parentFile!!.mkdirs()
        ZipOutputStream(outputStream()).use { zip ->
            repeat(pages) {
                zip.putNextEntry(ZipEntry("$it.jpg"))
                zip.write("$path $it".toByteArray())
            }
        }
    }

    @Test
    fun findsBooksInPlaceAndOnlyOnce() {
        comic("Truyện/tập 10.cbz")
        comic("Truyện/tập 2.cbz")
        comic(".trash/ẩn.cbz")
        comic("Android/data/x.cbz")
        File(phone, "hỏng.epub").writeText("không phải sách")
        File(phone, "note.txt").writeText("bỏ qua")
        File(phone, "a.pdf").writeText("%PDF-1.4 thử")

        assertEquals(LibraryScanner.Result(added = 3, skipped = 1, removed = 0), scanner.scan(phone))
        assertEquals(listOf("a", "tập 2", "tập 10"), store.list().map { it.title })
        assertEquals(File(phone, "Truyện/tập 2.cbz"), store.list()[1].source)
        assertTrue(store.list().all { it.dir.list()!!.contentEquals(arrayOf("meta.properties")) })
        assertEquals(0, scanner.scan(phone).added)
    }

    @Test
    fun followsMovedFilesAndForgetsDeletedOnes() {
        val a = comic("a.cbz")
        val b = comic("b.cbz")
        scanner.scan(phone)
        val id = store.list().first { it.title == "a" }.id
        File(phone, "mới").mkdirs()
        a.renameTo(File(phone, "mới/a.cbz"))
        b.delete()
        assertEquals(LibraryScanner.Result(added = 0, skipped = 0, removed = 1), scanner.scan(phone))
        val left = store.list().single()
        assertEquals(id, left.id)
        assertEquals(File(phone, "mới/a.cbz"), left.file)
    }

    @Test
    fun aNewVersionOfAFileStaysTheSameBook() {
        val file = comic("a.cbz", pages = 3)
        scanner.scan(phone)
        val book = store.list().single()
        File(book.dir, "cover.jpg").writeText("bìa cũ")
        comic("a.cbz", pages = 9)
        assertEquals(LibraryScanner.Result(added = 0, skipped = 0, removed = 0), scanner.scan(phone))
        assertEquals(book.id, store.list().single().id)
        assertEquals(listOf("meta.properties"), book.dir.list()!!.toList())
        assertEquals(9, store.list().single().let { it.openFiles().use(it::pageNames) }.size)

        // It is still known when it is moved, and when only its time changed.
        file.renameTo(File(phone, "b.cbz"))
        File(phone, "b.cbz").setLastModified(1_000_000)
        scanner.scan(phone)
        assertEquals(book.id to File(phone, "b.cbz"), store.list().single().let { it.id to it.file })
        assertEquals(book.addedAt, store.list().single().addedAt)
        comic("b.cbz", pages = 4)
        File(phone, "b.cbz").setLastModified(2_000_000)
        scanner.scan(phone)
        assertEquals("another name", 1, store.list().size)
    }

    @Test
    fun anotherKindOfBookInPlaceOfAFileIsAnotherBook() {
        comic("a.pdf")
        scanner.scan(phone)
        val old = store.list().single()
        File(phone, "a.pdf").writeText("%PDF-1.4 sách khác")
        assertEquals(1, scanner.scan(phone).added)
        assertTrue(store.list().single().id != old.id)
        assertFalse(old.dir.exists())
    }

    @Test
    fun droppingAFolderLeavesTheFilesAndOtherBooks() {
        val a = comic("A/a.cbz")
        val inner = comic("A/giữ/b.cbz")
        comic("AB/c.cbz")
        val copied = comic("d.cbz")
        store.add("d.cbz") { copied.inputStream() }
        val folders = listOf(File(phone, "A"), File(phone, "AB"))
        folders.forEach { scanner.scan(it) }
        val id = store.list().first { it.title == "a" }.id

        assertEquals(1, scanner.drop(folders[0], kept = listOf(folders[1], inner.parentFile!!)))
        assertEquals(listOf("b", "c", "d"), store.list().map { it.title })
        assertTrue(a.exists())

        scanner.scan(folders[0])
        assertEquals("the same book comes back", id, store.list().first { it.title == "a" }.id)
    }

    @Test
    fun aDroppedFolderCanBeBroughtBackUntilItIsForgotten() {
        comic("A/a.cbz")
        val folder = File(phone, "A")
        scanner.scan(folder)
        val before = store.list()

        scanner.drop(folder, kept = emptyList())
        assertEquals(emptyList<StoredBook>(), store.list())
        store.putBack()
        assertEquals(before, store.list())

        scanner.drop(folder, kept = emptyList())
        store.forgetSetAside()
        store.putBack()
        assertEquals(emptyList<StoredBook>(), store.list())
        assertEquals(emptyList<String>(), File(this.folder.root, "books").list().orEmpty().toList())
    }

    @Test
    fun aPickedFileIsReadInPlaceAndStaysWhenFoldersAreScanned() {
        comic("A/a.cbz")
        val picked = comic("khác/b.cbz")
        scanner.scan(File(phone, "A"))

        val book = store.addAt(picked)
        assertEquals(picked, book.file)
        assertTrue(book.dir.list()!!.contentEquals(arrayOf("meta.properties")))
        assertEquals("picked again", book.id, store.addAt(picked).id)
        assertEquals("found by a scan before", store.list().first { it.title == "a" }, store.addAt(File(phone, "A/a.cbz")))

        assertEquals(LibraryScanner.Result(added = 0, skipped = 0, removed = 0), scanner.scan(File(phone, "A")))
        assertEquals(listOf("a", "b"), store.list().map { it.title })
    }

    @Test
    fun aPickedFileThatWasCopiedBeforeStaysOneBook() {
        val file = comic("a.cbz")
        val copy = store.add("a.cbz") { file.inputStream() }
        assertEquals(copy, store.addAt(file))
        assertEquals(listOf(copy), store.list())
        assertTrue(copy.source.exists())
    }

    @Test
    fun aPickedFileThatIsNoBookIsNotAdded() {
        val broken = File(phone, "hỏng.epub").apply { writeText("không phải sách") }
        val empty = File(phone, "rỗng.epub").apply {
            ZipOutputStream(outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("mimetype"))
                zip.write("application/epub+zip".toByteArray())
            }
        }
        for (file in listOf(broken, empty)) assertThrows(BookException::class.java) { store.addAt(file) }
        assertEquals(emptyList<StoredBook>(), store.list())
        assertTrue(broken.exists() && empty.exists())
    }

    @Test
    fun aNameGivenByHandOutlivesScansAndDroppedFolders() {
        val copied = comic("b.cbz")
        store.add("b.cbz") { copied.inputStream() }
        val file = comic("a.cbz")
        scanner.scan(phone)
        fun find(title: String) = store.list().first { it.title == title }
        val names = BookNames.rename(BookNames.rename(emptyMap(), find("a"), " Tập 1 ", "Ai đó"), find("b"), "Tập 2", "")
        fun shown() = BookNames.apply(store.list(), names).map { it.title to it.author }
        val renamed = listOf("Tập 1" to "Ai đó", "Tập 2" to null)
        assertEquals(renamed, shown())

        // Looked at again because it changed on the phone, while the copy must still be known as the same book.
        file.setLastModified(file.lastModified() - 60_000)
        assertEquals(0, scanner.scan(phone).added)
        assertEquals(renamed, shown())

        scanner.drop(phone, kept = emptyList())
        store.forgetSetAside()
        assertEquals(listOf("Tập 2" to null), shown())
        scanner.scan(phone)
        assertEquals(renamed, shown())

        assertEquals("the old name again", setOf(find("b").id), BookNames.rename(names, find("a"), "a", "").keys)
    }

    @Test
    fun doesNotRepeatBooksCopiedBefore() {
        val file = comic("a.cbz")
        store.add("a.cbz") { file.inputStream() }
        assertEquals(0, scanner.scan(phone).added)
        assertEquals(1, store.list().size)
    }

    @Test
    fun stopsWhenAskedAndKeepsWhatItHas() {
        repeat(10) { comic("$it.cbz") }
        var found = 0
        scanner.scan(phone, isActive = { found < 4 }, onFound = { found = it })
        assertEquals(4, store.list().size)
    }

    @Test
    fun preparedPicturesOpenAndMissingFilesAreReported() {
        val file = comic("a.cbz")
        scanner.scan(phone)
        val book = store.prepare(store.list().single())
        assertTrue(book.hasPages)
        assertEquals(6, book.openFiles().use(book::pageNames).size)
        file.delete()
        val error = runCatching { store.prepare(book) }.exceptionOrNull() as BookException
        assertEquals(BookError.MISSING, error.error)
    }

    @Test
    fun searchIgnoresAccentsAndOrder() {
        comic("Đường về nhà.cbz")
        comic("Biển.cbz")
        scanner.scan(phone)
        assertEquals(listOf("Đường về nhà"), BookSearch.filter(store.list(), "nha duong").map { it.title })
        assertEquals(2, BookSearch.filter(store.list(), " ").size)
        assertFalse(BookSearch.filter(store.list(), "xyz").any())
    }

    @Test
    fun listsWhatChangedSinceTheLastTime() {
        comic("a.cbz")
        scanner.scan(phone)
        val first = store.list().single()
        assertEquals(first, store.list().single())
        comic("b.cbz")
        scanner.scan(phone)
        assertEquals(listOf("a", "b"), store.list().map { it.title })
        store.remove(first)
        assertEquals(listOf("b"), store.list().map { it.title })
    }

    private fun remove(title: String) = store.removeByHand(store.list().first { it.title == title })

    private fun titles() = store.list().map { it.title }

    private val nothing = LibraryScanner.Result(added = 0, skipped = 0, removed = 0)

    @Test
    fun aBookRemovedByHandStaysAwayWhereverItsFileLies() {
        val a = comic("a.cbz")
        comic("b.cbz")
        scanner.scan(phone)
        remove("a")
        assertEquals(nothing, scanner.scan(phone))
        File(phone, "mới").mkdirs()
        a.renameTo(File(phone, "mới/tên khác.cbz"))
        File(phone, "mới/tên khác.cbz").setLastModified(1_000_000)
        assertEquals(nothing, scanner.scan(phone))
        assertEquals(listOf("b"), titles())

        val later = BookStore(File(folder.root, "books"))
        assertEquals("after the app was closed", nothing, LibraryScanner(later).scan(phone))
        assertEquals("removed by a scan", 1, File(phone, "b.cbz").run { delete(); scanner.scan(phone).removed })
        comic("b.cbz")
        assertEquals("only what was removed by hand", 1, scanner.scan(phone).added)
    }

    @Test
    fun aNewVersionOfABookRemovedByHandStaysAwayToo() {
        comic("a.cbz", pages = 3)
        scanner.scan(phone)
        comic("a.cbz", pages = 9)
        scanner.scan(phone)
        remove("a")
        assertEquals(nothing, scanner.scan(phone))
        comic("a.cbz", pages = 3)
        assertEquals("the old one", nothing, scanner.scan(phone))
    }

    @Test
    fun aFileRemovedByHandTakesThePlaceOfAnotherBook() {
        val a = comic("a.cbz")
        val b = comic("b.cbz")
        scanner.scan(phone)
        remove("a")
        a.copyTo(b, overwrite = true)
        scanner.scan(phone)
        assertEquals("what was there is gone", emptyList<String>(), titles())
    }

    @Test
    fun aBookRemovedByHandComesBackWhenItIsPickedOrItsFolderIsAdded() {
        val a = comic("a.cbz")
        scanner.scan(phone)
        val id = store.list().single().id
        remove("a")
        assertEquals(id, store.addAt(a).id)
        a.setLastModified(1_000_000)
        assertEquals(nothing, scanner.scan(phone))
        assertEquals("it counts like any other again", listOf("a"), titles())

        remove("a")
        assertEquals(1, scanner.scan(phone, withRemoved = true).added)
        scanner.drop(phone, kept = emptyList())
        store.forgetSetAside()
        assertEquals("dropping a folder is no removal by hand", 1, scanner.scan(phone).added)
    }

    @Test
    fun aPickedFileThatCannotBeReadStaysRemoved() {
        val broken = File(phone, "a.cbr").apply { writeBytes("Rar!\u001a\u0007\u0000".toByteArray(Charsets.ISO_8859_1) + ByteArray(50)) }
        assertEquals(1, scanner.scan(phone).added)
        remove("a")
        assertTrue(runCatching { store.addAt(broken) }.isFailure)
        assertEquals(nothing, scanner.scan(phone))
    }

    @Test
    fun aCopyRemovedByHandIsNotFoundInAFolder() {
        val comic = comic("a.cbz")
        val text = File(phone, "b.txt").apply { writeText("Chương 1\n" + "Đây là một câu chuyện dài. ".repeat(40)) }
        // The second one is unpacked, and its file is not kept.
        for (file in listOf(comic, text)) store.add(file.name) { file.inputStream() }
        assertFalse(store.list().first { it.title == "b" }.source.exists())
        titles().forEach(::remove)
        assertEquals(nothing, scanner.scan(phone, withDocuments = true))
        assertEquals("picked", "b", store.addAt(text).title)
        assertEquals("the folder is added", 1, scanner.scan(phone, withDocuments = true, withRemoved = true).added)
    }

    @Test
    fun booksOfAnArchiveAreRemovedOneByOne() {
        val archive = File(phone, "tuyển tập.zip").apply {
            ZipOutputStream(outputStream()).use { zip ->
                for (name in listOf("một.pdf", "hai.pdf")) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write("%PDF-1.4 $name".toByteArray())
                }
            }
        }
        scanner.scan(phone)
        remove("một")
        archive.setLastModified(1_000_000)
        assertEquals(nothing, scanner.scan(phone))
        val moved = File(phone, "khác.zip").also(archive::renameTo)
        assertEquals(nothing, scanner.scan(phone))
        assertEquals(listOf("hai"), titles())
        assertEquals("the folder is added", 1, scanner.scan(phone, withRemoved = true).added)

        remove("một")
        remove("hai")
        assertEquals(nothing, scanner.scan(phone))
        store.addAt(moved)
        assertEquals("picked", listOf("hai", "một"), titles())
        remove("hai")
        store.addAt(moved)
        assertEquals("picked while a part of it is there", listOf("hai", "một"), titles())
    }

    @Test
    fun whatAnInterruptedImportLeftIsDeletedButNothingInUse() {
        val books = File(folder.root, "books")
        for (name in listOf(".import-1", ".look-2", ".aside-3")) File(books, "$name/content").mkdirs()
        val file = comic("a.cbz")
        store.add("a.cbz") {
            store.forgetUnfinished()
            assertEquals("the one in use, and what can be undone", 2, books.list()!!.size)
            file.inputStream()
        }
        store.forgetUnfinished()
        assertEquals(setOf(".aside-3", store.list().single().id), books.list()!!.toSet())
    }

    /** Stands for Android, which opens nothing but the [open] folders. */
    private inner class Chosen(var open: List<File>) : ChosenFolders {
        override fun isNeeded(file: File) = file.startsWith(phone)
        override fun covers(file: File) = open.any(file::startsWith)
        override fun find(file: File) = file.takeIf { covers(it) && it.exists() }?.let(::item)
        override fun list(folder: File) = folder.takeIf(::covers)?.listFiles()?.map(::item)
        override fun open(file: File) = file.takeIf(::covers)?.let(::FileInputStream)
        private fun item(file: File) = PhoneItem(file, file.isDirectory, file.length(), file.lastModified())
    }

    @Test
    fun booksStayTheSameWhenAccessChanges() {
        comic("Truyện/a.cbz")
        comic("Khác/b.cbz")
        assertEquals(2, scanner.scan(phone).added)
        val ids = store.list().map { it.id }
        val chosen = Chosen(listOf(File(phone, "Truyện")))
        Phone.chosen = chosen
        try {
            // Nothing is known about the folders that are closed, so nothing in them is gone.
            assertEquals(LibraryScanner.Result(0, 0, 0), scanner.scan(File(phone, "Truyện")))
            assertEquals(LibraryScanner.Result(0, 0, 0), scanner.scan(File(phone, "Khác")))
            assertEquals(ids, store.list().map { it.id })
            val (a, b) = store.list()
            assertEquals(6, store.prepare(a).openFiles().use(a::pageNames).size)
            assertEquals(BookError.CLOSED, assertThrows(BookException::class.java) { store.prepare(b) }.error)

            chosen.open += File(phone, "Khác")
            assertEquals("b", store.prepare(b).title)
            b.file!!.delete()
            assertEquals(BookError.MISSING, assertThrows(BookException::class.java) { store.prepare(b) }.error)
            assertEquals(1, scanner.scan(File(phone, "Khác")).removed)
        } finally {
            Phone.chosen = null
        }
    }
}
