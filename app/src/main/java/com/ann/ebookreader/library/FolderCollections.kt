package com.ann.ebookreader.library

import com.ann.ebookreader.book.Archives
import com.ann.ebookreader.book.NaturalOrder
import com.ann.ebookreader.book.StoredBook
import java.io.File

/**
 * Makes a collection of every folder, or archive, that holds books of one kind. A folder with a single book counts as part
 * of the folder around it, as many comics have a folder for each volume. What the reader did by hand stays.
 */
object FolderCollections {

    /**
     * [roots] are the folders being scanned. Books lying right in one of them, or in one of the [plain]
     * folders, where things of all sorts gather, belong to no collection.
     */
    fun follow(data: CollectionData, books: List<StoredBook>, roots: List<File>, plain: Set<File>): Result {
        val present = books.mapTo(HashSet()) { it.id }
        val fixed = data.collections.flatMapTo(HashSet(data.loose)) { if (it.folder == null) it.books else it.byHand }
        val now = data.collections.toTypedArray<BookCollection?>()
        val new = ArrayList<BookCollection>()
        for (comics in listOf(false, true)) {
            val ours = data.collections.filter { it.comics == comics }
            val groups = groups(
                books = books.filter { it.isComic == comics },
                roots = roots,
                stops = plain + roots,
                known = ours.mapNotNullTo(HashSet()) { it.folder },
                gone = data.gone.filter { it.comics == comics }.mapTo(HashSet()) { it.path },
            ).mapValues { (_, ids) -> ids - fixed }
            val folders = foldersOf(ours, groups)
            data.collections.forEachIndexed { i, collection ->
                if (collection.comics != comics || collection.folder == null) return@forEachIndexed
                val folder = folders[collection]
                now[i] = if (folder != null) {
                    collection.copy(folder = folder, books = (collection.byHand + groups.getValue(folder)).distinct())
                } else {
                    // The folder is not scanned any more. A name given by the reader counts again when it comes back.
                    collection.copy(books = collection.books.filter { it in collection.byHand || it !in present })
                        .takeIf { it.isNamed || it.books.any(present::contains) }
                }
            }
            new += (groups - folders.values.toSet()).filterValues { it.size > 1 }
                .map { (folder, ids) -> BookCollection(File(folder).shownName(), comics, ids, folder) }
                .sortedWith(compareBy(NaturalOrder) { it.name })
        }
        return Result(data.copy(collections = named(now.filterNotNull() + new)), new.size)
    }

    class Result(val data: CollectionData, val added: Int)

    /** The books of each folder, by its path. */
    private fun groups(
        books: List<StoredBook>,
        roots: List<File>,
        stops: Set<File>,
        known: Set<String>,
        gone: Set<String>,
    ): Map<String, List<String>> {
        val byDepth = HashMap<Int, HashMap<File, MutableList<String>>>()
        fun put(folder: File, ids: List<String>) {
            byDepth.getOrPut(folder.depth()) { HashMap() }.getOrPut(folder) { ArrayList() } += ids
        }
        for (book in books) {
            val holder = book.holder ?: continue
            if (roots.any(holder::startsWith)) put(holder, listOf(book.id))
        }
        val groups = HashMap<String, List<String>>()
        // From the innermost folders outwards.
        for (depth in (byDepth.keys.maxOrNull() ?: 0) downTo 1) {
            for ((folder, ids) in byDepth[depth].orEmpty()) {
                when {
                    // The last two would break the file the collections are kept in.
                    folder in stops || folder.path in gone || '\t' in folder.path || '\n' in folder.path -> Unit
                    ids.size > 1 || folder.path in known -> groups[folder.path] = ids
                    else -> folder.parentFile?.let { put(it, ids) }
                }
            }
        }
        return groups
    }

    private fun parts(folder: File) = folder.path.split('/').filter(String::isNotEmpty).dropLast(1) + folder.shownName()

    /** An archive with several books counts as a folder. */
    private fun File.shownName() = if (extension.lowercase() in Archives.PLAIN + Archives.COMICS) nameWithoutExtension else name

    private fun File.depth() = path.count { it == '/' }

    /** The folder of each collection that has one now. One that was renamed or moved is known by its books. */
    private fun foldersOf(collections: List<BookCollection>, groups: Map<String, List<String>>): Map<BookCollection, String> {
        val found = HashMap<BookCollection, String>()
        for (c in collections) if (c.folder != null && c.folder in groups) found[c] = c.folder
        val open = groups - found.values.toSet()
        collections.filter { it.folder != null && it !in found }
            .flatMap { c -> open.map { (folder, ids) -> Triple(c, folder, ids.count(c.books.toSet()::contains)) } }
            .filter { (_, _, common) -> common > 0 }
            .sortedByDescending { (_, _, common) -> common }
            .forEach { (c, folder, _) -> if (c !in found && folder !in found.values) found[c] = folder }
        return found
    }

    /** Names those of folders after them, with the folders around when that is needed to tell them apart. */
    private fun named(collections: List<BookCollection>): List<BookCollection> {
        val (own, given) = collections.partition { it.folder != null && !it.isNamed }
        val taken = given.mapTo(HashSet()) { it.comics to it.name }
        val parts = own.associateWith { parts(File(it.folder.orEmpty())) }
        val used = own.associateWithTo(HashMap()) { 1 }
        fun name(c: BookCollection) = parts.getValue(c).takeLast(used.getValue(c)).joinToString(" / ").let(::cleanName)
        fun key(c: BookCollection) = c.comics to name(c)
        while (true) {
            val count = own.groupingBy(::key).eachCount()
            val unclear = own.filter { (count.getValue(key(it)) > 1 || key(it) in taken) && used.getValue(it) < parts.getValue(it).size }
            if (unclear.isEmpty()) break
            for (c in unclear) used[c] = used.getValue(c) + 1
        }
        return collections.map { if (it in used) it.copy(name = name(it)) else it }
    }
}
