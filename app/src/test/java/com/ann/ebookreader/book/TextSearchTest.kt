package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSearchTest {

    private val text = "Đường  về\nnhà. ĐƯỜNG xa, duong gần; Mu\u031ba rơi."

    private fun find(query: String) = TextSearch.find(text, query).map { text.substring(it.first, it.last + 1) }

    @Test
    fun ignoresCaseAccentsAndLineBreaks() {
        assertEquals(listOf("Đường", "ĐƯỜNG", "duong"), find("duong"))
        assertEquals(listOf("Đường  về\nnhà"), find("duong ve nha"))
        assertEquals(listOf("Mu\u031ba"), find("mua"))
    }

    @Test
    fun accentsThatAreTypedCount() {
        assertEquals(listOf("Đường", "ĐƯỜNG"), find("đường"))
        assertEquals(emptyList<String>(), find("dường"))
        assertEquals(emptyList<String>(), find("  "))
    }

    @Test
    fun showsTheWordsAround() {
        val hit = TextSearch.hit(text, TextSearch.find(text, "xa").first(), 3, "2")
        assertEquals(SearchHit(3, "2", "Đường về nhà. ĐƯỜNG ", "xa", ", duong gần; Mu\u031ba rơi."), hit)
    }
}
