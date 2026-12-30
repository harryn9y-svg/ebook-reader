package com.ann.ebookreader.library

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CollectionStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "data/collections") }
    private val store by lazy { CollectionStore(file) }

    @Test
    fun savedCollectionsComeBack() {
        store.put(null, BookCollection("  Manga\tA ", comics = true, listOf("a", "b", "a")))
        store.put(null, BookCollection("Trống", comics = false, emptyList()))
        assertEquals(
            listOf(BookCollection("Manga A", true, listOf("a", "b")), BookCollection("Trống", false, emptyList())),
            CollectionStore(file).list(),
        )
    }

    @Test
    fun bookIsInOneCollectionOnly() {
        store.put(null, BookCollection("A", true, listOf("a", "b")))
        store.put(null, BookCollection("B", true, listOf("b", "c")))
        assertEquals(listOf(listOf("a"), listOf("b", "c")), store.list().map { it.books })
        assertEquals(listOf(listOf("a"), listOf("c")), store.takeOut("b").map { it.books })
    }

    @Test
    fun renamingKeepsTheBooksAndMergesTwins() {
        store.put(null, BookCollection("A", true, listOf("a")))
        store.put(null, BookCollection("B", true, listOf("b")))
        store.put("A", BookCollection("C", true, listOf("a", "d")))
        assertEquals(listOf(BookCollection("C", true, listOf("a", "d")), BookCollection("B", true, listOf("b"))), store.list())
        store.put("B", BookCollection("C", true, listOf("b")))
        assertEquals(listOf(BookCollection("C", true, listOf("a", "d", "b"))), store.list())
        // The same name among the text books is another collection.
        store.put(null, BookCollection("C", false, listOf("x")))
        assertEquals(1, store.remove(BookCollection("C", true, emptyList())).size)
    }
}
