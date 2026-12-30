package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MobiSplitterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun split(body: String, ncx: String = ""): List<String> {
        val dir = folder.root
        File(dir, "part00000.html").writeText("<html><head><guide></guide></head><body>$body</body></html>")
        File(dir, "toc.ncx").writeText("<ncx><navMap>$ncx</navMap></ncx>")
        File(dir, "content.opf").writeText(
            """<package><manifest><item id="part00000" href="part00000.html" media-type="application/xhtml+xml"/>""" +
                """<item id="n" href="toc.ncx" media-type="application/x-dtbncx+xml"/></manifest>""" +
                """<spine toc="n"><itemref idref="part00000"/></spine></package>""",
        )
        MobiSplitter.split(dir)
        return TextBookParser.parse(DirBookFiles(dir)).chapters.map { File(dir, it.path).readText() }
    }

    private fun point(title: String, id: String) =
        """<navPoint><navLabel><text>$title</text></navLabel><content src="part00000.html#$id"/></navPoint>"""

    @Test
    fun splitsAtPageBreaksAndRewritesLinks() {
        val chapters = split(
            """<p>Một <a href="#0002">tới hai</a></p><mbp:pagebreak/><a id="0001"></a><mbp:pagebreak/><a id="0002"></a><p>Hai</p>""",
            point("Hai", "0002"),
        )
        assertEquals(2, chapters.size)
        assertTrue(chapters[0].contains("""href="split00001.html#0002""""))
        val toc = TextBookParser.parse(DirBookFiles(folder.root)).toc
        assertEquals(listOf(TocEntry("Hai", 1, "0002", 0)), toc)
        assertFalse(File(folder.root, "part00000.html").exists())
    }

    @Test
    fun splitsHugeTextWithoutPageBreaks() {
        val paragraphs = (1..6000).map { "<p>Đoạn số $it của một cuốn sách rất dài không có dấu ngắt trang.</p>" }
        val chapters = split(paragraphs.joinToString(""))
        assertTrue(chapters.size > 2)
        assertTrue(chapters.all { it.length < 200_000 })
        val text = chapters.joinToString("") { it.substringAfter("<body>").substringBefore("</body>") }
        assertEquals(paragraphs.joinToString(""), text)
    }

    @Test
    fun smallBookStaysWhole() {
        assertEquals(1, split("<p>Ngắn</p>").size)
    }

    @Test
    fun `finds out whether there is anything between two page breaks`() {
        fun has(html: String) = MobiSplitter.hasContent(html, 0, html.length)
        for (empty in listOf("", " \n", "<p>&nbsp;</p>", "<a id=\"x\"></a>\u00a0", "<i></i><image2>", "<P align=\"center\"> </P>")) assertFalse(empty, has(empty))
        for (full in listOf("a", "<p>Chữ</p>", "<IMG src=\"1\">", "<hr/>", "<p>&amp;</p>", "&nbsp;.", "1 < 2")) assertTrue(full, has(full))
        assertFalse(MobiSplitter.hasContent("<p>a</p><p> </p>b", 8, 16))
    }
}
