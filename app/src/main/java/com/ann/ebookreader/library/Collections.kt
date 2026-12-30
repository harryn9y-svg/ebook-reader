package com.ann.ebookreader.library

import com.ann.ebookreader.book.StoredBook
import java.io.File

/** Books put together by the reader or by a folder. A collection holds either text books or comics, a book is in one at most. */
data class BookCollection(
    val name: String,
    val comics: Boolean,
    val books: List<String>,
    /** Path of the folder on the phone whose books it follows, null for one made by hand. */
    val folder: String? = null,
    /** The reader gave a collection of a folder another name. */
    val isNamed: Boolean = false,
    /** Those of the [books] that the reader put into a collection of a folder. */
    val byHand: List<String> = emptyList(),
)

/** The collections, and what the reader decided about them, which no scan may change. */
data class CollectionData(
    val collections: List<BookCollection> = emptyList(),
    /** Books taken out of a collection. */
    val loose: Set<String> = emptySet(),
    /** Folders whose collection was removed. */
    val gone: Set<GoneFolder> = emptySet(),
) {
    /**
     * With what [other], from a backup, has and is not here yet. What was decided here by hand stays, but what only a
     * scan put together gives way to what the reader had decided then: after a new start of the app the scan comes first.
     */
    fun merge(other: CollectionData): CollectionData {
        val decided = collections.flatMapTo(HashSet(loose)) { if (it.folder == null) it.books else it.byHand }
        val nowLoose = other.loose - decided
        val moved = HashSet(nowLoose)
        val result = collections.toMutableList<BookCollection>()
        for (theirs in other.collections) {
            val byHand = (if (theirs.folder == null) theirs.books else theirs.byHand).filter { it !in decided && it !in moved }
            moved += byHand
            for (i in result.indices) result[i] = result[i].without(byHand.toSet())
            val held = result.flatMapTo(HashSet(loose + moved)) { it.books }
            val books = theirs.books.filter { it in byHand || it !in held }
            val same = result.indexOfFirst { it.comics == theirs.comics && it.folder != null && it.folder == theirs.folder }
            val at = if (same >= 0) same else result.indexOfFirst { it.comics == theirs.comics && it.name == theirs.name }
            if (at < 0) {
                val isGone = theirs.folder != null && GoneFolder(theirs.folder, theirs.comics) in gone
                if (!isGone && (books.isNotEmpty() || theirs.books.isEmpty())) result += theirs.copy(books = books, byHand = theirs.byHand.filter(books::contains))
                continue
            }
            val ours = result[at]
            val isFree = result.none { it.comics == theirs.comics && it.name == theirs.name }
            val takesName = at == same && theirs.isNamed && !ours.isNamed && isFree
            result[at] = ours.copy(
                name = if (takesName) theirs.name else ours.name,
                isNamed = ours.isNamed || takesName,
                // Books of another folder would stay in a collection of the same name for good.
                books = ours.books + if (at == same || theirs.folder == null) books else byHand,
                byHand = if (ours.folder == null) emptyList() else ours.byHand + byHand,
            )
        }
        for (i in result.indices) if (result[i].folder != null) result[i] = result[i].without(nowLoose)
        // A folder whose collection was removed: a scan has made it again, but nothing is left in it.
        val kept = result.filterNot { c ->
            c.folder != null && c.books.isEmpty() && !c.isNamed && GoneFolder(c.folder, c.comics) in other.gone
        }
        val followed = kept.mapNotNullTo(HashSet()) { c -> c.folder?.let { GoneFolder(it, c.comics) } }
        return CollectionData(kept, loose + nowLoose, gone + (other.gone - followed))
    }
}

data class GoneFolder(val path: String, val comics: Boolean)

private fun BookCollection.without(books: Set<String>) = copy(books = this.books - books, byHand = byHand - books)

internal fun cleanName(name: String) = name.replace(Regex("\\s+"), " ").trim()

/** Blocking: call from a background thread. */
class CollectionStore(private val file: File) {

    fun list(): List<BookCollection> = read().collections

    /** Saves [new] in place of the collection called [old], or adds it. Its books leave their former collections. */
    fun put(old: String?, new: BookCollection): List<BookCollection> {
        val data = read()
        val at = data.collections.indexOfFirst { it.name == old && it.comics == new.comics }
        val former = data.collections.getOrNull(at)
        val name = cleanName(new.name)
        val books = new.books.distinct()
        val clean = BookCollection(
            name = name,
            comics = new.comics,
            books = books,
            folder = former?.folder,
            isNamed = former?.folder != null && (former.isNamed || former.name != name),
            byHand = if (former?.folder == null) emptyList() else books.filter { it in former.byHand || it !in former.books },
        )
        val rest = data.collections.map { it.without(books.toSet()) }
        // Another collection of this name takes the books in, instead of there being two of them.
        val twin = rest.indexOfFirst { it.name == name && it.comics == clean.comics }.takeIf { it >= 0 && it != at }
        val left = former?.books.orEmpty() - books.toSet()
        // Only one folder can be followed.
        val gone = if (twin != null && rest[twin].folder != null) former?.folder else null
        return save(
            data.copy(
                collections = when {
                    twin != null -> rest.mapIndexed { i, c -> if (i == twin) c.with(clean) else c }.filterIndexed { i, _ -> i != at }
                    at >= 0 -> rest.mapIndexed { i, c -> if (i == at) clean else c }
                    else -> rest + clean
                },
                loose = data.loose - books.toSet() + left,
                gone = data.gone + listOfNotNull(gone?.let { GoneFolder(it, clean.comics) }),
            ),
        )
    }

    private fun BookCollection.with(other: BookCollection): BookCollection {
        val all = books + other.books
        return when {
            folder != null -> copy(books = all, byHand = byHand + other.books)
            other.folder != null -> copy(books = all, folder = other.folder, isNamed = true, byHand = books + other.byHand)
            else -> copy(books = all)
        }
    }

    /** The books of a folder do not come together again by themselves. */
    fun remove(collection: BookCollection): List<BookCollection> {
        val data = read()
        val (removed, kept) = data.collections.partition { it.name == collection.name && it.comics == collection.comics }
        val followed = removed.filter { it.folder != null }
        return save(
            data.copy(
                collections = kept,
                loose = data.loose + followed.flatMap { it.books },
                gone = data.gone + followed.mapNotNull { c -> c.folder?.let { GoneFolder(it, c.comics) } },
            ),
        )
    }

    /** No scan puts the book into a collection again. */
    fun takeOut(book: String): List<BookCollection> {
        val data = read()
        return save(data.copy(collections = data.collections.map { it.without(setOf(book)) }, loose = data.loose + book))
    }

    /** The book left the library. */
    fun forget(book: String): List<BookCollection> {
        val data = read()
        return save(data.copy(collections = data.collections.map { it.without(setOf(book)) }))
    }

    /** Brings the collections in line with the folders of the [books], see [FolderCollections]. Returns how many are new. */
    fun follow(books: List<StoredBook>, roots: List<File>, plain: Set<File>): Int {
        val before = read()
        val after = FolderCollections.follow(before, books, roots, plain)
        if (after.data != before) save(after.data)
        return after.added
    }

    /** Adds what [other] has and is not here yet, see [CollectionData.merge]. */
    fun merge(other: CollectionData) {
        val before = read()
        val after = before.merge(other)
        if (after != before) save(after)
    }

    fun read(): CollectionData =
        CollectionRows.of(runCatching { file.readLines() }.getOrDefault(emptyList()).map { it.split('\t') })

    private fun save(data: CollectionData): List<BookCollection> {
        val temp = File(file.path + ".new")
        file.parentFile?.mkdirs()
        temp.writeText(CollectionRows.rows(data).joinToString("\n") { it.joinToString("\t") })
        temp.renameTo(file)
        return data.collections
    }
}

/** The collections as lines of a file, also of a backup. */
object CollectionRows {

    private const val COMICS = "comics"
    private const val TEXT = "text"
    private const val LOOSE = "loose"
    private const val GONE = "gone"
    private const val NAMED = "named"

    fun rows(data: CollectionData): List<List<String>> =
        data.collections.map { c ->
            val row = listOf(kind(c.comics), c.name, c.books.joinToString(","))
            if (c.folder == null) row else row + listOf(c.folder, if (c.isNamed) NAMED else "", c.byHand.joinToString(","))
        } + data.gone.map { listOf(GONE, kind(it.comics), it.path) } +
            (if (data.loose.isEmpty()) emptyList() else listOf(listOf(LOOSE, "", data.loose.joinToString(","))))

    /** Damaged rows are skipped. */
    fun of(lines: List<List<String>>): CollectionData {
        val rows = lines.filter { it.size >= 3 }
        return CollectionData(
            collections = rows.filter { it[0] == COMICS || it[0] == TEXT }.map {
                BookCollection(
                    name = it[1],
                    comics = it[0] == COMICS,
                    books = ids(it[2]),
                    folder = it.getOrNull(3)?.ifEmpty { null },
                    isNamed = it.getOrNull(4) == NAMED,
                    byHand = ids(it.getOrNull(5).orEmpty()),
                )
            },
            loose = rows.filter { it[0] == LOOSE }.flatMap { ids(it[2]) }.toSet(),
            gone = rows.filter { it[0] == GONE }.map { GoneFolder(it[2], it[1] == COMICS) }.toSet(),
        )
    }

    private fun ids(text: String) = text.split(',').filter(String::isNotEmpty)

    private fun kind(comics: Boolean) = if (comics) COMICS else TEXT
}
