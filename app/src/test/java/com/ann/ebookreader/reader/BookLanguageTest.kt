package com.ann.ebookreader.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BookLanguageTest {

    @Test
    fun recognisesVietnameseText() {
        assertTrue(BookLanguage.isVietnamese("Người lái đò lặng lẽ chống sào, đưa khách sang bờ bên kia."))
        assertFalse(BookLanguage.isVietnamese("The café owner naïvely ordered a crème brûlée."))
        assertFalse(BookLanguage.isVietnamese("L'élève a mangé à la fenêtre où il était assis."))
        assertFalse(BookLanguage.isVietnamese(""))
    }

    @Test
    fun pronouncesWordsInTheirOwnLanguage() {
        fun spoken(words: String, book: String) = BookLanguage.ofWords(words, Locale.forLanguageTag(book)).language
        assertEquals("en", spoken("quiet", "en"))
        assertEquals("fr", spoken("élève", "fr"))
        assertEquals("vi", spoken("lặng lẽ", "en"))
        assertEquals("vi", spoken("xanh", "vi"))
        assertEquals("en", spoken("serendipity", "vi"))
        assertEquals("en", spoken("New York", "vi"))
        assertEquals("ja", spoken("猫が好き", "en"))
        assertEquals("ja", spoken("猫", "ja"))
        assertEquals("zh", spoken("猫", "en"))
    }

    @Test
    fun understandsEveryWayToWriteALanguage() {
        for (code in listOf("vi", "vi-VN", "vi_VN", "VIE", " vie ")) assertEquals("vi", BookLanguage.declared(code)?.language)
        for (code in listOf(null, "", "und", "zzz")) assertNull(BookLanguage.declared(code))
    }
}
