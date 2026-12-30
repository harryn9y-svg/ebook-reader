package com.ann.ebookreader.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationTextTest {

    @Test
    fun cleansTheSelection() {
        assertEquals("serendipity", TranslationText.prepare("  seren\u00ADdipity\u00A0 "))
        assertEquals("a quiet place\nThe end", TranslationText.prepare("a  quiet\t place\n\n \n The end\n"))
        assertEquals("猫が好き", TranslationText.prepare("猫が好き"))
    }

    @Test
    fun ignoresSelectionsWithoutText() {
        for (text in listOf("", " \n", "\u200B", "“…”")) assertNull(TranslationText.prepare(text))
    }

    @Test
    fun shortensLongSelectionsAtAWord() {
        val text = TranslationText.prepare("word ".repeat(2000))!!
        assertTrue(text.length in 4900..TranslationText.MAX_LENGTH)
        assertTrue(text.endsWith("word"))
        assertEquals(TranslationText.MAX_LENGTH, TranslationText.prepare("猫".repeat(6000))!!.length)
    }

    @Test
    fun translatesIntoVietnameseAndVietnameseIntoEnglish() {
        assertEquals("vi", TranslationText.target("en"))
        assertEquals("vi", TranslationText.target("ja"))
        assertEquals("en", TranslationText.target("vi"))
    }
}
