package com.ann.ebookreader.library

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionMergeTest {

    private fun byHand(name: String, vararg books: String) = BookCollection(name, true, books.toList())
    private fun ofFolder(name: String, vararg books: String, hand: List<String> = emptyList(), path: String = "/s/$name", isNamed: Boolean = false) =
        BookCollection(name, true, books.toList(), path, isNamed, hand)

    @Test
    fun everythingComesBackToAnEmptyApp() {
        val old = CollectionData(listOf(byHand("A", "1"), byHand("Trống"), ofFolder("B", "2", "3", hand = listOf("3"))), setOf("4"), setOf(GoneFolder("/s/C", true)))
        assertEquals(old, CollectionData().merge(old))
        assertEquals("again", old, old.merge(old))
    }

    @Test
    fun whatAScanMadeGivesWayToWhatWasDecidedBefore() {
        // After a new start the scan found all books in their folders.
        val scanned = CollectionData(listOf(ofFolder("B", "1", "2", "3", "4"), ofFolder("C", "5", "6")))
        val old = CollectionData(
            listOf(byHand("Yêu thích", "1"), ofFolder("Tên mới", "2", "3", path = "/s/B", isNamed = true)),
            loose = setOf("4", "5", "6"),
            gone = setOf(GoneFolder("/s/C", true)),
        )
        assertEquals(
            CollectionData(listOf(ofFolder("Tên mới", "2", "3", path = "/s/B", isNamed = true), byHand("Yêu thích", "1")), old.loose, old.gone),
            scanned.merge(old),
        )
    }

    @Test
    fun whatWasDecidedHereStays() {
        val here = CollectionData(listOf(byHand("A", "1", "2"), ofFolder("B", "3", isNamed = true)), loose = setOf("4"), gone = setOf(GoneFolder("/s/D", true)))
        val old = CollectionData(listOf(byHand("X", "1", "4", "5"), ofFolder("Khác", "3", path = "/s/B", isNamed = true), ofFolder("D", "6", "7")), loose = setOf("2"))
        assertEquals(CollectionData(here.collections + byHand("X", "5"), here.loose, here.gone), here.merge(old))
    }

    @Test
    fun oneNameIsOneCollection() {
        val merged = CollectionData(listOf(byHand("A", "1"))).merge(CollectionData(listOf(byHand("A", "2"), ofFolder("A", "3", "4", hand = listOf("4")))))
        assertEquals(listOf(byHand("A", "1", "2", "4")), merged.collections)
    }

    @Test
    fun foldersInsideOthersAreNotScannedTwice() {
        fun files(vararg paths: String) = paths.map(::File)
        assertEquals(files("/s/A", "/s/B"), ScannedFolders.merge(files("/s/A"), files("/s/A/x", "/s/B", "/s/A")))
        assertEquals(files("/t", "/s"), ScannedFolders.merge(files("/s/A", "/t"), files("/s")))
    }
}
