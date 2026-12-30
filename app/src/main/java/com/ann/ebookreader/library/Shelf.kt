package com.ann.ebookreader.library

import com.ann.ebookreader.book.BookSearch
import com.ann.ebookreader.book.NaturalOrder
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.progress.ReadingPlace

enum class ShelfTab { TEXT, COMICS }

enum class ShelfOrder { RECENT, TITLE, PROGRESS }

enum class ShelfGroup { COLLECTION, AUTHOR, NONE }

enum class ReadState { UNREAD, READING, FINISHED }

/** How the library is shown. */
data class ShelfView(
    val group: ShelfGroup = ShelfGroup.COLLECTION,
    /** Null for all books. */
    val state: ReadState? = null,
    val order: ShelfOrder = ShelfOrder.RECENT,
    val asList: Boolean = false,
)

/** How far a book has been read. */
data class Progress(val fraction: Float, val chapter: String?, val openedAt: Long) {
    val percent: Int get() = (fraction * 100).toInt()
    val isFinished: Boolean get() = fraction >= 0.99f

    companion object {
        /** Null for a book that was never read. */
        fun of(place: ReadingPlace): Progress? =
            if (place.readAt > 0) Progress(place.progress ?: 0f, place.chapter, place.readAt) else null
    }
}

/** Where the reader is in each book. [finished] holds those that count as read, wherever they were left. */
data class ReadStates(private val progress: Map<String, Progress> = emptyMap(), private val finished: Set<String> = emptySet()) {

    operator fun get(book: StoredBook): ReadState = when {
        book.id in finished -> ReadState.FINISHED
        else -> progress[book.id].let { if (it == null) ReadState.UNREAD else if (it.isFinished) ReadState.FINISHED else ReadState.READING }
    }

    fun fraction(book: StoredBook): Float = if (get(book) == ReadState.FINISHED) 1f else progress[book.id]?.fraction ?: 0f

    fun percent(book: StoredBook): Int = (fraction(book) * 100).toInt()

    /** Of all the [books] together. */
    fun fraction(books: List<StoredBook>): Float = if (books.isEmpty()) 0f else books.sumOf { fraction(it).toDouble() }.toFloat() / books.size

    fun finishedOf(books: List<StoredBook>): Int = books.count { get(it) == ReadState.FINISHED }

    fun openedAt(book: StoredBook): Long = progress[book.id]?.openedAt ?: 0

    /** The one of the [volumes] to go on with: begun and read last, or else the first that was not read. */
    fun next(volumes: List<StoredBook>): StoredBook? =
        volumes.filter { get(it) == ReadState.READING }.maxByOrNull(::openedAt) ?: volumes.firstOrNull { get(it) == ReadState.UNREAD }
}

sealed interface ShelfItem {
    data class Book(val book: StoredBook) : ShelfItem
    data class Collection(val collection: BookCollection, val books: List<StoredBook>) : ShelfItem

    /** Text books by the same author. */
    data class Author(val name: String, val books: List<StoredBook>) : ShelfItem
}

/** What the library shows. */
object Shelf {

    /** The groups come first, then the books that are in none. A search or a [ShelfView.state] looks for single books. */
    fun items(
        books: List<StoredBook>,
        collections: List<BookCollection>,
        states: ReadStates,
        tab: ShelfTab,
        view: ShelfView = ShelfView(),
        query: String = "",
    ): List<ShelfItem> {
        val comics = tab == ShelfTab.COMICS
        val matching = books.filter { it.isComic == comics && (view.state == null || states[it] == view.state) }
        val shown = sort(BookSearch.filter(matching, query), states, view.order)
        val groups = when {
            query.isNotBlank() || view.state != null || view.group == ShelfGroup.NONE -> emptyList()
            // Comics rarely say who made them.
            view.group == ShelfGroup.AUTHOR && !comics -> authors(shown)
            else -> collections(collections, books, comics)
        }
        val grouped = groups.flatMap { it.second }.mapTo(HashSet()) { it.id }
        return sortGroups(groups, shown, states, view.order).map { it.first } + shown.filter { it.id !in grouped }.map(ShelfItem::Book)
    }

    private fun authors(books: List<StoredBook>): List<Pair<ShelfItem, List<StoredBook>>> =
        books.filter { !it.author.isNullOrBlank() }.groupBy { it.author.orEmpty().trim() }.map { (name, of) ->
            val inOrder = of.sortedWith(byTitle)
            ShelfItem.Author(name, inOrder) to inOrder
        }

    /** The text books of an author. */
    fun by(author: String, books: List<StoredBook>): List<StoredBook> =
        books.filter { !it.isComic && it.author?.trim() == author }.sortedWith(byTitle)

    private fun collections(all: List<BookCollection>, books: List<StoredBook>, comics: Boolean): List<Pair<ShelfItem, List<StoredBook>>> {
        val byId = books.associateBy { it.id }
        return all.filter { it.comics == comics }.mapNotNull { collection ->
            val inside = collection.books.distinct().mapNotNull(byId::get).sortedWith(byTitle)
            // One of a folder that has no book in the library now.
            if (inside.isEmpty() && collection.folder != null) null else ShelfItem.Collection(collection, inside) to inside
        }
    }

    /** In the order of their books, that is the first of them in [shown]. */
    private fun sortGroups(
        groups: List<Pair<ShelfItem, List<StoredBook>>>,
        shown: List<StoredBook>,
        states: ReadStates,
        order: ShelfOrder,
    ): List<Pair<ShelfItem, List<StoredBook>>> = when (order) {
        ShelfOrder.TITLE -> groups.sortedWith(byName { nameOf(it.first) })
        ShelfOrder.PROGRESS -> groups.sortedByDescending { states.fraction(it.second) }
        ShelfOrder.RECENT -> {
            val places = shown.withIndex().associate { (place, book) -> book.id to place }
            groups.sortedBy { (_, books) -> books.minOfOrNull { places[it.id] ?: Int.MAX_VALUE } ?: Int.MAX_VALUE }
        }
    }

    private fun nameOf(item: ShelfItem): String = when (item) {
        is ShelfItem.Book -> item.book.title
        is ShelfItem.Collection -> item.collection.name
        is ShelfItem.Author -> item.name
    }

    /** Without those of folders that have no book in the library now. */
    fun shown(collections: List<BookCollection>, books: List<StoredBook>): List<BookCollection> {
        val ids = books.mapTo(HashSet()) { it.id }
        return collections.filter { it.folder == null || it.books.any(ids::contains) }
    }

    /** [tab], or the other one when only that one has books. */
    fun tabWithBooks(books: List<StoredBook>, tab: ShelfTab): ShelfTab =
        if (books.isEmpty() || books.any { it.isComic == (tab == ShelfTab.COMICS) }) tab else ShelfTab.entries.first { it != tab }

    /** Volumes of a series read best by title, whatever the order of the library. */
    fun inside(collection: BookCollection, books: List<StoredBook>): List<StoredBook> {
        val ids = collection.books.toSet()
        return books.filter { it.id in ids }.sortedWith(byTitle)
    }

    /** The volume after [book] in the collection it is in; null after the last one. */
    fun next(book: StoredBook, collections: List<BookCollection>, books: List<StoredBook>): StoredBook? {
        val series = collections.firstOrNull { it.comics && book.id in it.books } ?: return null
        val volumes = inside(series, books)
        val at = volumes.indexOfFirst { it.id == book.id }
        return if (at < 0) null else volumes.getOrNull(at + 1)
    }

    /** Books that were opened and not read to the end, the last read first. [off]: see ReadingLog.takenOff. */
    fun reading(books: List<StoredBook>, progress: Map<String, Progress>, off: Map<String, Long> = emptyMap()): List<StoredBook> =
        lastReadFirst(books, progress) { book ->
            progress[book.id].let { it != null && !it.isFinished && it.openedAt > (off[book.id] ?: -1) }
        }

    /**
     * [once] holds the books that were finished before, even when they are being read again. One that is in
     * [off] has to be finished again.
     */
    fun finished(
        books: List<StoredBook>,
        progress: Map<String, Progress>,
        once: Set<String>,
        off: Map<String, Long> = emptyMap(),
    ): List<StoredBook> = lastReadFirst(books, progress) { book ->
        val now = progress[book.id]
        val offAt = off[book.id]
        if (offAt == null) book.id in once || now?.isFinished == true else now != null && now.isFinished && now.openedAt > offAt
    }

    private fun lastReadFirst(books: List<StoredBook>, progress: Map<String, Progress>, choose: (StoredBook) -> Boolean) =
        books.filter(choose).sortedByDescending { progress[it.id]?.openedAt ?: 0 }

    private fun sort(books: List<StoredBook>, states: ReadStates, order: ShelfOrder): List<StoredBook> = when (order) {
        ShelfOrder.TITLE -> books.sortedWith(byTitle)
        ShelfOrder.PROGRESS -> books.sortedWith(compareByDescending<StoredBook>(states::fraction).then(byTitle))
        ShelfOrder.RECENT -> books.sortedWith(compareByDescending<StoredBook> { maxOf(states.openedAt(it), it.addedAt) }.then(byTitle))
    }

    /** A, Ă and Â belong together. */
    private val byTitle: Comparator<StoredBook> = compareBy<StoredBook, String>(NaturalOrder) { it.plainTitle }.thenBy(NaturalOrder) { it.title }

    /** For one sort: finding out the plain name once for each is enough. */
    private fun <T> byName(nameOf: (T) -> String): Comparator<T> {
        val plain = HashMap<String, String>()
        return compareBy<T, String>(NaturalOrder) { plain.getOrPut(nameOf(it)) { BookSearch.plain(nameOf(it)) } }.thenBy(NaturalOrder, nameOf)
    }
}
