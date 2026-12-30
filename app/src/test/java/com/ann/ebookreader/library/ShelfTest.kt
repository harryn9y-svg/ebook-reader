package com.ann.ebookreader.library

import com.ann.ebookreader.book.BookFormat
import com.ann.ebookreader.book.StoredBook
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ShelfTest {

    private fun book(id: String, title: String, author: String? = null, comic: Boolean = false, added: Long = 0) =
        StoredBook(id, title, author, BookFormat.EPUB, File(id), hasPages = comic, isComic = comic, addedAt = added)

    private val books = listOf(
        book("t1", "Số đỏ", "Vũ Trọng Phụng", added = 1),
        book("t2", "Lão Hạc", "Nam Cao", added = 3),
        book("t3", "Ẩn danh", added = 2),
        book("m10", "Manga A, tập 10", comic = true, added = 4),
        book("m2", "Manga A, tập 2", comic = true, added = 5),
        book("m", "Truyện lẻ", comic = true, added = 6),
    )
    private val series = BookCollection("Manga A", comics = true, books = listOf("m10", "m2", "đã xóa"))
    private val progress = mapOf("t1" to Progress(0.5f, "Chương 3", openedAt = 9), "t3" to Progress(0.1f, null, openedAt = 7))

    private fun ids(
        tab: ShelfTab,
        view: ShelfView = ShelfView(),
        query: String = "",
        collections: List<BookCollection> = listOf(series),
        states: ReadStates = ReadStates(progress),
    ) =
        Shelf.items(books, collections, states, tab, view, query).map {
            when (it) {
                is ShelfItem.Book -> it.book.id
                is ShelfItem.Author -> it.name + it.books.map(StoredBook::id)
                is ShelfItem.Collection -> it.collection.name + it.books.map(StoredBook::id)
            }
        }

    @Test
    fun theNextVolumeFollowsByNumber() {
        fun next(id: String, collections: List<BookCollection> = listOf(series), of: List<StoredBook> = books) =
            Shelf.next(books.first { it.id == id }, collections, of)?.id
        assertEquals("m10", next("m2"))
        assertEquals("the last one", null, next("m10"))
        assertEquals("in no collection", null, next("m"))
        assertEquals("text books", null, next("t1", listOf(BookCollection("Truyện ngắn", comics = false, books = listOf("t1", "t2")))))
        val renamed = books.map { if (it.id == "m10") it.copy(title = "Manga A, tập 1") else it }
        assertEquals("a new name moves it", null, next("m2", of = renamed))
        assertEquals("m2", next("m10", of = renamed))
    }

    @Test
    fun ordersTheBooks() {
        assertEquals(listOf("t1", "t3", "t2"), ids(ShelfTab.TEXT))
        assertEquals(listOf("t3", "t2", "t1"), ids(ShelfTab.TEXT, ShelfView(order = ShelfOrder.TITLE)))
        assertEquals(listOf("t1", "t3", "t2"), ids(ShelfTab.TEXT, ShelfView(order = ShelfOrder.PROGRESS)))
    }

    @Test
    fun groupsByAuthorOrNotAtAll() {
        val byAuthor = ShelfView(group = ShelfGroup.AUTHOR)
        assertEquals(listOf("Vũ Trọng Phụng[t1]", "Nam Cao[t2]", "t3"), ids(ShelfTab.TEXT, byAuthor))
        assertEquals("comics stay in their collections", listOf("Manga A[m2, m10]", "m"), ids(ShelfTab.COMICS, byAuthor))
        assertEquals(listOf("m", "m2", "m10"), ids(ShelfTab.COMICS, ShelfView(group = ShelfGroup.NONE)))
        assertEquals(listOf("t1"), Shelf.by("Vũ Trọng Phụng", books).map { it.id })
    }

    @Test
    fun findsBooksByHowFarTheyWereRead() {
        val states = ReadStates(progress + ("m2" to Progress(0.4f, null, 9)), finished = setOf("t1", "m2"))
        fun with(state: ReadState, tab: ShelfTab = ShelfTab.TEXT) = ids(tab, ShelfView(state = state), states = states)
        assertEquals("ticked before the end", listOf("t1"), with(ReadState.FINISHED))
        assertEquals(listOf("t3"), with(ReadState.READING))
        assertEquals(listOf("t2"), with(ReadState.UNREAD))
        assertEquals("not in groups", listOf("m2"), with(ReadState.FINISHED, ShelfTab.COMICS))
    }

    @Test
    fun ordersTheCollections() {
        val others = listOf(BookCollection("Đảo", true, listOf("m")), BookCollection("Bến", true, emptyList()), BookCollection("Cũ", true, emptyList(), folder = "/x"))
        val states = ReadStates(mapOf("m2" to Progress(1f, null, 1)))
        fun order(order: ShelfOrder) = ids(ShelfTab.COMICS, ShelfView(order = order), collections = listOf(series) + others, states = states)
        assertEquals("that of a folder without books is not shown", listOf("Đảo[m]", "Manga A[m2, m10]", "Bến[]"), order(ShelfOrder.RECENT))
        assertEquals(listOf("Bến[]", "Đảo[m]", "Manga A[m2, m10]"), order(ShelfOrder.TITLE))
        assertEquals("Manga A[m2, m10]", order(ShelfOrder.PROGRESS).first())
    }

    @Test
    fun aCollectionKnowsHowFarItWasReadAndWhereToGoOn() {
        val volumes = Shelf.inside(series, books)
        fun states(vararg read: Pair<String, Float>) = ReadStates(read.withIndex().associate { (i, it) -> it.first to Progress(it.second, null, i + 1L) })
        assertEquals("the first one to begin with", "m2", states().next(volumes)?.id)
        assertEquals("m10", states("m2" to 1f).next(volumes)?.id)
        assertEquals("the one read last", "m10", states("m2" to 0.5f, "m10" to 0.1f).next(volumes)?.id)
        assertEquals(null, states("m2" to 1f, "m10" to 1f).next(volumes))
        assertEquals(0.75f, states("m2" to 1f, "m10" to 0.5f).fraction(volumes), 0.001f)
        assertEquals(1, states("m2" to 1f, "m10" to 0.5f).finishedOf(volumes))
        assertEquals(0f, states().fraction(emptyList()), 0f)
    }

    @Test
    fun booksBeingReadAndFinishedOnesComeLastReadFirst() {
        val progress = progress + ("m" to Progress(1f, null, openedAt = 8)) + ("m2" to Progress(0.2f, null, openedAt = 10))
        assertEquals(listOf("m2", "t1", "t3"), Shelf.reading(books, progress).map { it.id })
        // The third was finished once and is being read again.
        assertEquals(listOf("m", "t3"), Shelf.finished(books, progress, once = setOf("t3", "đã xóa")).map { it.id })
    }

    @Test
    fun aBookTakenOffAListComesBackWhenItIsReadOn() {
        fun reading(off: Map<String, Long>) = Shelf.reading(books, progress, off).map { it.id }
        assertEquals(listOf("t3"), reading(mapOf("t1" to 9L)))
        assertEquals("read since then", listOf("t1", "t3"), reading(mapOf("t1" to 8L)))

        fun finished(fraction: Float, openedAt: Long) =
            Shelf.finished(books, mapOf("m" to Progress(fraction, null, openedAt)), once = setOf("m"), off = mapOf("m" to 8L)).map { it.id }
        assertEquals(emptyList<String>(), finished(1f, 8))
        assertEquals("only being read again", emptyList<String>(), finished(0.2f, 9))
        assertEquals(listOf("m"), finished(1f, 10))
    }

    @Test
    fun collectionsComeFirstWithTheirBooksInOrder() =
        assertEquals(listOf("Manga A[m2, m10]", "m"), ids(ShelfTab.COMICS))

    @Test
    fun newBooksAreNotHiddenOnTheOtherTab() {
        val comics = books.filter { it.isComic }
        assertEquals(ShelfTab.COMICS, Shelf.tabWithBooks(comics, ShelfTab.TEXT))
        assertEquals(ShelfTab.COMICS, Shelf.tabWithBooks(books, ShelfTab.COMICS))
        assertEquals(ShelfTab.TEXT, Shelf.tabWithBooks(emptyList(), ShelfTab.TEXT))
    }

    @Test
    fun namesGivenByHandOrderCollectionsAndAreFound() {
        val names = mapOf("m10" to BookName("Manga A tập 1", "Ai đó"))
        val renamed = BookNames.apply(books, names)
        assertEquals(listOf("m10", "m2"), Shelf.inside(series, renamed).map { it.id })
        val found = Shelf.items(renamed, listOf(series), ReadStates(progress), ShelfTab.COMICS, ShelfView(order = ShelfOrder.TITLE), "ai do")
        assertEquals(listOf("Manga A tập 1"), found.map { (it as ShelfItem.Book).book.title })
    }

    @Test
    fun searchFindsSingleBooks() = assertEquals(listOf("m2", "m10"), ids(ShelfTab.COMICS, query = "manga a"))
}
