package com.ann.ebookreader.book

import java.io.File

/**
 * Adds every book below a folder. Books are only looked at and stay where they are: nothing is
 * copied, so a library of any size takes next to no extra space.
 */
class LibraryScanner(private val store: BookStore) {

    data class Result(val added: Int, val skipped: Int, val removed: Int)

    /**
     * [withDocuments] adds text and Word files, which are often not books. Those in the library already stay in any case.
     * Books the reader removed by hand are passed over, and not counted, unless the scan is [withRemoved].
     */
    fun scan(folder: File, withDocuments: Boolean = false, withRemoved: Boolean = false, isActive: () -> Boolean = { true }, onFound: (Int) -> Unit = {}): Result {
        val known = store.list()
        val byPath = known.mapNotNull { book -> book.file?.let { it.path to book } }.toMap()
        // Handed to the store, which would go through the whole library for each file.
        val inFile = known.filter { it.file != null }.groupBy { it.file?.path }
        val copies = known.filter { it.file == null }
        var added = 0
        var skipped = 0
        val extensions = if (withDocuments) EXTENSIONS + DOCUMENTS else EXTENSIONS
        val folders = ArrayDeque(listOf(folder))
        val seen = HashSet<String>()
        // A folder that may not be read says nothing about what is in it.
        var isAllSeen = true
        while (folders.isNotEmpty() && isActive()) {
            val items = Phone.list(folders.removeFirst())
            if (items == null) isAllSeen = false
            for (item in items.orEmpty().sortedWith(compareBy(NaturalOrder) { it.file.name })) {
                if (!isActive()) break
                val file = item.file
                seen += file.path
                when {
                    file.name.startsWith(".") -> Unit
                    // Private folders of other apps: unreadable, and full of things that are not books.
                    item.isFolder -> if (file.name != "Android") folders += file
                    item.size == 0L || (file.extension.lowercase() !in extensions && file.path !in byPath) -> Unit
                    byPath[file.path]?.let { store.isUnchanged(it, item) && !(withRemoved && it.entry != null && store.lacksBooks(file)) } == true -> Unit
                    else -> runCatching { store.link(file, copies, inFile[file.path].orEmpty(), withRemoved) }
                        .onSuccess { new -> repeat(new) { onFound(++added) } }
                        // Most archives on a phone have nothing to do with books.
                        .onFailure { if (!it.isEmptyArchive(file)) skipped++ }
                }
            }
        }
        var removed = 0
        if (isActive() && isAllSeen) {
            val prefix = folder.path.trimEnd('/') + "/"
            for (book in store.list()) {
                val file = book.file ?: continue
                if (file.path.startsWith(prefix) && file.path !in seen && Phone.find(file) == null) {
                    store.remove(book)
                    removed++
                }
            }
        }
        return Result(added, skipped, removed)
    }

    private fun Throwable.isEmptyArchive(file: File) =
        this is BookException && error == BookError.EMPTY && file.extension.lowercase() in Archives.PLAIN

    /**
     * Takes the books found below [folder] out of the library, except those that one of the [kept]
     * folders holds too. The files on the phone are not touched, and since a book is known by its
     * content, its reading place and bookmarks are there again when the folder comes back.
     * Until the store forgets them, the books can be put back.
     */
    fun drop(folder: File, kept: List<File>): Int {
        store.forgetSetAside()
        return store.list()
            .filter { book -> book.file?.let { file -> file.startsWith(folder) && kept.none(file::startsWith) } == true }
            .onEach(store::setAside)
            .size
    }

    private companion object {
        val EXTENSIONS = setOf("epub", "pdf", "mobi", "prc", "azw", "azw3", "fb2") + Archives.COMICS + Archives.PLAIN
        val DOCUMENTS = setOf("txt", "docx")
    }
}
