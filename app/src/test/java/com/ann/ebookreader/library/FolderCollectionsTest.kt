package com.ann.ebookreader.library

import com.ann.ebookreader.book.BookFormat
import com.ann.ebookreader.book.StoredBook
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FolderCollectionsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val phone = File("/storage/emulated/0")
    private val plain = setOf(File(phone, "Download"), File(phone, "Documents"))
    private var roots = listOf(File(phone, "Sách"))
    private lateinit var store: CollectionStore

    @Before
    fun makeStore() {
        store = CollectionStore(File(folder.root, "collections"))
    }

    /** A comic for each path, known by the name of its file. Text books end in .epub. */
    private fun books(vararg paths: String) = paths.map { path ->
        val file = File(phone, path)
        val comic = file.extension != "epub"
        StoredBook(file.nameWithoutExtension, file.name, null, if (comic) BookFormat.ZIP_COMIC else BookFormat.EPUB, File("x"), comic, file, comic)
    }

    private fun scan(vararg paths: String): Int = store.follow(books(*paths), roots, plain)

    /** Also shows that everything is read back from the file. */
    private fun shown() = CollectionStore(File(folder.root, "collections")).list().associate { it.name to it.books.sorted().joinToString("") }

    @Test
    fun foldersWithSeveralBooksBecomeCollections() {
        assertEquals(1, scan("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/B/3.cbz", "Sách/4.cbz", "Sách/5.cbz", "Khác/C/6.cbz", "Khác/C/7.cbz"))
        assertEquals(mapOf("A" to "12"), shown())
        assertEquals("nothing new", 0, scan("Sách/A/1.cbz", "Sách/A/2.cbz"))
    }

    @Test
    fun aFolderForEachVolumeCountsAsTheFolderAroundIt() {
        assertEquals(1, scan("Sách/Bộ/Tập 1/1.cbz", "Sách/Bộ/Tập 2/x/2.cbz", "Sách/Bộ/3.cbz", "Sách/Lẻ/4.cbz"))
        assertEquals(mapOf("Bộ" to "123"), shown())
    }

    @Test
    fun anArchiveWithSeveralBooksCountsAsAFolder() {
        fun inside(archive: String, entry: String) = books(archive).single().copy(id = entry, entry = "$entry.cbz")
        val all = listOf(inside("Sách/Bộ A.zip", "1"), inside("Sách/Bộ A.zip", "2"), inside("Sách/B/3.rar", "3"), inside("Sách/B/4.7z", "4"))
        assertEquals(2, store.follow(all, roots, plain))
        assertEquals(mapOf("B" to "34", "Bộ A" to "12"), shown())
    }

    @Test
    fun foldersWhereEverythingLandsAreNoCollections() {
        roots = listOf(phone)
        scan("Download/1.cbz", "Download/2.cbz", "Documents/3.cbz", "Documents/4.cbz", "Download/A/5.cbz", "Download/A/6.cbz")
        assertEquals(mapOf("A" to "56"), shown())
    }

    @Test
    fun textBooksAndComicsAreKeptApart() {
        assertEquals(2, scan("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/A/3.epub", "Sách/A/4.epub"))
        assertEquals(listOf(false to listOf("3", "4"), true to listOf("1", "2")), store.list().map { it.comics to it.books }.sortedBy { it.first })
        assertEquals(setOf("A"), store.list().map { it.name }.toSet())
    }

    @Test
    fun foldersOfTheSameNameAreToldApart() {
        store.put(null, BookCollection("C", true, listOf("9")))
        scan("Sách/X/A/1.cbz", "Sách/X/A/2.cbz", "Sách/Y/A/3.cbz", "Sách/Y/A/4.cbz", "Sách/C/5.cbz", "Sách/C/6.cbz")
        assertEquals(mapOf("C" to "9", "X / A" to "12", "Y / A" to "34", "Sách / C" to "56"), shown())
    }

    @Test
    fun aCollectionFollowsItsFolder() {
        scan("Sách/A/1.cbz", "Sách/A/2.cbz")
        assertEquals("a new volume", 0, scan("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/A/3.cbz"))
        assertEquals(mapOf("A" to "123"), shown())
        assertEquals("another name", 0, scan("Sách/B/1.cbz", "Sách/B/2.cbz", "Sách/B/3.cbz"))
        assertEquals(mapOf("B" to "123"), shown())
        scan("Sách/B/1.cbz", "Sách/C/2.cbz", "Sách/C/3.cbz")
        assertEquals("one is left, two moved", mapOf("B" to "1", "C" to "23"), shown())
    }

    @Test
    fun whatTheReaderDidStays() {
        val files = arrayOf("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/A/3.cbz", "Sách/B/4.cbz", "Sách/B/5.cbz", "Sách/6.cbz")
        scan(*files)
        store.takeOut("3")
        store.put("A", store.list().first { it.name == "A" }.copy(name = "Tên hay", books = listOf("1", "2", "6")))
        store.remove(store.list().first { it.name == "B" })
        assertEquals(0, scan(*files, "Sách/A/7.cbz", "Sách/B/8.cbz", "Sách/B/9.cbz"))
        assertEquals(mapOf("Tên hay" to "1267"), shown())
        // Not even when the folder of the removed collection gets another name.
        scan(*files.map { it.replace("/B/", "/D/").replace("/A/", "/E/") }.toTypedArray())
        assertEquals(mapOf("Tên hay" to "126"), shown())
        // Until the book is put back by hand.
        store.put("Tên hay", store.list().single().copy(books = listOf("1", "2", "3", "6")))
        scan(*files)
        assertEquals(mapOf("Tên hay" to "1236"), shown())
    }

    @Test
    fun booksInCollectionsMadeByHandAreNotTakenAway() {
        store.put(null, BookCollection("Của tôi", true, listOf("1", "2")))
        assertEquals("only one is free", 0, scan("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/A/3.cbz"))
        assertEquals(1, scan("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/A/3.cbz", "Sách/A/4.cbz"))
        assertEquals(mapOf("Của tôi" to "12", "A" to "34"), shown())
    }

    @Test
    fun aCollectionTakenIntoOneMadeByHandGoesOnFollowing() {
        store.put(null, BookCollection("Của tôi", true, listOf("9")))
        scan("Sách/A/1.cbz", "Sách/A/2.cbz")
        store.put("A", store.list().last().copy(name = "Của tôi"))
        scan("Sách/A/1.cbz", "Sách/A/2.cbz", "Sách/A/3.cbz")
        assertEquals(mapOf("Của tôi" to "1239"), shown())
    }

    @Test
    fun collectionsOfFoldersThatAreNotScannedAnyMoreAreHidden() {
        val left = books("Sách/5.cbz")
        scan("Sách/A/1.cbz", "Sách/A/2.cbz")
        assertEquals(emptyList<BookCollection>(), Shelf.shown(store.list(), left))
        store.put("A", store.list().single().copy(name = "Tên hay"))
        roots = listOf(File(phone, "Khác"))
        scan()
        assertEquals(emptyList<BookCollection>(), Shelf.shown(store.list(), left))
        roots = listOf(File(phone, "Sách"))
        scan("Sách/A/1.cbz", "Sách/A/2.cbz")
        assertEquals("the folder came back", mapOf("Tên hay" to "12"), shown())
    }

    @Test
    fun readsTheFileOfEarlierVersions() {
        File(folder.root, "collections").writeText("comics\tCũ\t1,2\ntext\tTrống\t")
        assertEquals(listOf(BookCollection("Cũ", true, listOf("1", "2")), BookCollection("Trống", false, emptyList())), store.list())
    }
}
