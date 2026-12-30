package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PictureBooksTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun pages(chapters: List<String>): List<String>? {
        val dir = folder.root
        repeat(20) { File(dir, "$it.jpg").writeText("x") }
        chapters.forEachIndexed { i, body ->
            File(dir, "c$i.html").writeText("<html><head><title>Trang thứ $i của truyện này</title></head><body>$body</body></html>")
        }
        val book = TextBook(
            files = DirBookFiles(dir), title = null, author = null, language = null, coverPath = null,
            chapters = chapters.indices.map { Chapter("c$it.html", 1) }, toc = emptyList(), about = BookAbout(),
        )
        return PictureBooks.pages(book)
    }

    @Test
    fun mangaKeepsReadingOrder() {
        val expected = (0..9).map { "$it.jpg" }
        assertEquals(expected, pages((0..9).map { """<div><img alt="Trang" src="$it.jpg"/></div>""" }))
        assertEquals(expected, pages((0..9).map { """<svg viewBox="0 0 1 1"><image width="1" xlink:href="$it.jpg"/></svg>&nbsp;""" }))
        assertEquals(expected, pages(listOf((0..9).joinToString("") { """<p>$it</p><img src='$it.jpg'>""" })))
    }

    @Test
    fun missingPicturesAreSkipped() {
        assertEquals(6, pages((15..20).map { """<img src="$it.jpg"/><img src="$it.png"/>""" } + """<img src="0.jpg"/>""")?.size)
    }

    @Test
    fun booksWithTextStayText() {
        val text = "Ngày xửa ngày xưa có một người kể chuyện. ".repeat(5)
        assertNull(pages((0..9).map { """<p>$text</p><img src="$it.jpg"/>""" }))
        assertNull(pages(listOf("<p>$text</p>")))
        assertNull(pages(listOf("""<img src="1.jpg"/>""")))
    }
}
