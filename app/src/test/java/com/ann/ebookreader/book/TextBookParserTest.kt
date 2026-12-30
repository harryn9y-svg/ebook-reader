package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

class TextBookParserTest {

    private class MemoryFiles(private val map: Map<String, String>) : BookFiles {
        override val names = map.keys.toList()
        override fun exists(path: String) = path in map
        override fun size(path: String) = map[path]?.length?.toLong() ?: 0
        override fun open(path: String): InputStream? = map[path]?.byteInputStream()
        override fun close() = Unit
    }

    private val container = """<container xmlns="urn:x"><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>"""

    private fun opf(manifest: String, spine: String) = """<?xml version="1.0"?>
        <!DOCTYPE package SYSTEM "http://example.invalid/never-fetched.dtd">
        <opf:package xmlns:opf="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/">
        <opf:metadata><dc:title> Số  đỏ </dc:title><dc:creator>Vũ Trọng Phụng</dc:creator><dc:language>vi</dc:language></opf:metadata>
        <opf:manifest>$manifest</opf:manifest><opf:spine toc="ncx">$spine</opf:spine></opf:package>"""

    private val chapters = """<opf:item id="a" href="ch%201.xhtml" media-type="application/xhtml+xml"/>
        <opf:item id="b" href="b.xhtml" media-type="application/xhtml+xml"/>"""
    private val spine = """<opf:itemref idref="a"/><opf:itemref idref="missing"/><opf:itemref idref="b"/>"""

    private fun book(vararg extra: Pair<String, String>, manifest: String = "") = MemoryFiles(
        mapOf(
            "META-INF/container.xml" to container,
            "OPS/book.opf" to opf(chapters + manifest, spine),
            "OPS/ch 1.xhtml" to "<html/>",
            "OPS/b.xhtml" to "<html/>",
        ) + extra,
    )

    @Test
    fun readsMetadataAndSpine() {
        val book = TextBookParser.parse(book())
        assertEquals("Số đỏ", book.title)
        assertEquals("Vũ Trọng Phụng", book.author)
        assertEquals("vi", book.language)
        assertEquals(listOf("OPS/ch 1.xhtml", "OPS/b.xhtml"), book.chapters.map { it.path })
        assertTrue(book.toc.isEmpty())
    }

    private fun about(metadata: String): BookAbout {
        val files = MemoryFiles(
            mapOf(
                "META-INF/container.xml" to container,
                "OPS/book.opf" to opf(chapters, spine).replace("</opf:metadata>", "$metadata</opf:metadata>"),
                "OPS/b.xhtml" to "<html/>",
            ),
        )
        return TextBookParser.parse(files).about
    }

    @Test
    fun tellsWhatTheFileSaysAboutTheBook() {
        assertEquals(BookAbout(), about(""))
        assertEquals(
            BookAbout("Tủ sách Vàng", "2", "NXB Trẻ", 2015, null, listOf("Văn học", "Trào phúng"), "Đoạn \"một\" & hai\nĐoạn ba"),
            about(
                """<dc:publisher>NXB Trẻ</dc:publisher><dc:date opf:event="modification">2020-01-02</dc:date><dc:date>2015-05-01T00:00:00</dc:date>
                <dc:subject>Văn học</dc:subject><dc:subject>Trào phúng</dc:subject><dc:subject>Văn học</dc:subject>
                <dc:description>&lt;div&gt;&lt;p&gt;Đoạn &lt;b&gt;&amp;quot;một&amp;#34;&lt;/b&gt; &amp;amp;&amp;nbsp;hai&lt;/p&gt;&lt;p&gt; &lt;/p&gt;Đoạn ba&lt;/div&gt;</dc:description>
                <opf:meta name="calibre:series" content="Tủ sách Vàng"/><opf:meta name="calibre:series_index" content="2.0"/>""",
            ),
        )
    }

    @Test
    fun readsTheSeriesOfEpub3AndSkipsUnknownYears() {
        val about = about(
            """<dc:date>0101-01-01T00:00:00+00:00</dc:date><opf:meta property="belongs-to-collection" id="c">Bộ A</opf:meta>
            <opf:meta property="group-position" refines="#c">3</opf:meta>""",
        )
        assertEquals(BookAbout(series = "Bộ A", volume = "3"), about)
    }

    @Test
    fun readsNestedNcx() {
        val ncx = """<ncx><navMap><navPoint><navLabel><text>Một</text></navLabel><content src="ch%201.xhtml"/>
            <navPoint><navLabel><text>Một.1</text></navLabel><content src="b.xhtml#x"/></navPoint></navPoint></navMap></ncx>"""
        val book = TextBookParser.parse(
            book("OPS/toc.ncx" to ncx, manifest = """<opf:item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>"""),
        )
        assertEquals(listOf(TocEntry("Một", 0, "", 0), TocEntry("Một.1", 1, "x", 1)), book.toc)
    }

    @Test
    fun readsEpub3Nav() {
        val nav = """<html xmlns:epub="http://www.idpf.org/2007/ops"><body><nav epub:type="landmarks"><ol><li><a href="b.xhtml">Sai</a></li></ol></nav>
            <nav epub:type="toc"><ol><li><a href="ch%201.xhtml#t">Chương <i>1</i></a></li></ol></nav></body></html>"""
        val book = TextBookParser.parse(book("OPS/nav.xhtml" to nav, manifest = """<opf:item id="n" href="nav.xhtml" properties="nav"/>"""))
        assertEquals(listOf(TocEntry("Chương 1", 0, "t", 0)), book.toc)
    }

    @Test
    fun brokenTocDoesNotBreakBook() {
        val book = TextBookParser.parse(
            book("OPS/toc.ncx" to "<ncx><navMap>", manifest = """<opf:item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>"""),
        )
        assertEquals(2, book.chapters.size)
    }

    @Test
    fun reportsDrmButAcceptsObfuscatedFonts() {
        fun encryption(uri: String) = "META-INF/encryption.xml" to
            """<encryption xmlns:enc="e"><enc:CipherReference URI="$uri"/></encryption>"""
        assertEquals(2, TextBookParser.parse(book(encryption("OPS/font.otf"))).chapters.size)
        val e = assertThrows(BookException::class.java) { TextBookParser.parse(book(encryption("OPS/b.xhtml"))) }
        assertEquals(BookError.DRM, e.error)
    }

    @Test
    fun corruptPackageIsReported() {
        val files = MemoryFiles(mapOf("META-INF/container.xml" to container, "OPS/book.opf" to "<package>"))
        assertEquals(BookError.CORRUPT, assertThrows(BookException::class.java) { TextBookParser.parse(files) }.error)
    }
}
