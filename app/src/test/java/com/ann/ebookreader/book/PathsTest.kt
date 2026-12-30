package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Test

class PathsTest {

    @Test
    fun resolvesRelativeToFile() {
        assertEquals("OEBPS/img/1.jpg", Paths.resolve("OEBPS/text/c1.xhtml", "../img/1.jpg"))
        assertEquals("OEBPS/text/c2.xhtml", Paths.resolve("OEBPS/text/c1.xhtml", "c2.xhtml#id"))
        assertEquals("content.html", Paths.resolve("content.opf", "content.html"))
    }

    @Test
    fun neverLeavesTheBook() {
        assertEquals("etc/passwd", Paths.resolve("a/b.html", "../../../etc/passwd"))
    }

    @Test
    fun decodesPercentAndKeepsPlus() {
        assertEquals("Chương 1+2.html", Paths.decode("Ch%C6%B0%C6%A1ng%201+2.html"))
        assertEquals("100%.html", Paths.decode("100%.html"))
    }
}
