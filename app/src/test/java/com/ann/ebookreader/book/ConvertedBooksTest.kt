package com.ann.ebookreader.book

import com.ann.ebookreader.backup.Backup
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Text, FB2 and Word files, from the file to the book that the reader opens. */
class ConvertedBooksTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val out by lazy { folder.newFolder("out") }

    private fun file(name: String, bytes: ByteArray) = File(folder.root, name).apply { writeBytes(bytes) }

    private fun open(file: File, format: BookFormat): TextBook {
        assertEquals(format, BookImporter.prepare(file, out))
        return TextBookParser.parse(DirBookFiles(File(out, BookImporter.CONTENT)))
    }

    private fun txt(text: String) = open(file("a.txt", text.toByteArray()), BookFormat.TXT)

    private fun TextBook.html(chapter: Int) = files.open(chapters[chapter].path)!!.use { it.reader().readText() }.substringAfter("<body>").substringBefore("</body>").trim()

    private fun TextBook.titles() = toc.map { "  ".repeat(it.depth) + it.title }

    private fun error(block: () -> Unit) = assertThrows(BookException::class.java) { block() }.error

    // ---- TXT

    @Test
    fun findsTheChaptersOfAText() {
        val book = txt("Truyện thử\n\nPhần 1\nChương 1: Mở đầu\nĐoạn <một> & hai\n\nĐoạn hai\nChương 2\nNội dung\n* * *\nPHẦN II\nChương Ba. Kết\nHết")
        assertEquals(listOf("Phần 1", "  Chương 1: Mở đầu", "  Chương 2", "PHẦN II", "  Chương Ba. Kết"), book.titles())
        assertEquals(listOf(1, 1, 2, 3, 3), book.toc.map { it.chapter })
        assertEquals("<p>Truyện thử</p>", book.html(0))
        assertEquals("<h1 id=\"h0\">Phần 1</h1>\n<h2 id=\"h1\">Chương 1: Mở đầu</h2>\n<p>Đoạn &lt;một&gt; &amp; hai</p>\n<p>Đoạn hai</p>", book.html(1))
        assertTrue(book.html(2).endsWith("<p class=\"c\">* * *</p>"))
        assertEquals(null, book.title)
    }

    @Test
    fun aPrintedTableOfContentsIsNoHeading() {
        val book = txt("Mục lục\nPhần 1\nChương 1\nChương 2\nPhần 2\nChương 3\nPhần 1\nChương 1\nA\nChương 2\nB\nPhần 2\nChương 3\nC")
        assertEquals(listOf("Phần 1", "  Chương 1", "  Chương 2", "Phần 2", "  Chương 3"), book.titles())
        assertEquals(4, book.chapters.size)
        assertEquals(6, Regex("<p>").findAll(book.html(0)).count())
    }

    @Test
    fun knowsChaptersFromSentences() {
        for (line in listOf("Chương 1", "CHƯƠNG XII: Gió", "Chương mười hai", "Hồi thứ nhất", "Hồi 5 Đánh trận", "chương 7 đánh nhau", "Chapter One", "Chapter 3. Home", "Lời nói đầu", "Epilogue")) {
            assertEquals(line, ChapterLines.CHAPTER, ChapterLines.rank(line))
        }
        for (line in listOf("Phần 1", "Quyển hai: Trăng", "Tập 3", "PART II", "Book One")) assertEquals(line, ChapterLines.PART, ChapterLines.rank(line))
        for (line in listOf(
            "Phần lớn mọi người", "Hồi hai mươi tuổi, tôi đi xa", "Phần hai người kia thì im lặng", "Chương 1 kể về một cậu bé.", "Hồi 1975, trời mưa",
            "Chương trình hôm nay", "Tập 3 người", "Phần mở đầu", "Chương ", "part of me", "Chương 1 " + "dài ".repeat(40),
        )) assertEquals(line, null, ChapterLines.rank(line))
    }

    @Test
    fun readsEveryEncoding() {
        val text = "Tiếng Việt: ấ ề ộ ữ đ Đ, chữ có dấu.\r\nDòng hai"
        // Windows writes the accents behind the letters.
        val old = "Ti\u00EA\u0301ng Vi\u00EA\u0323t: \u00E2\u0301 \u00EA\u0300 \u00F4\u0323 \u01B0\u0303 đ Đ, ch\u01B0\u0303 có d\u00E2\u0301u.\r\nDo\u0300ng hai"
        val files = listOf(
            text.toByteArray(),
            "\uFEFF$text".toByteArray(),
            "\uFEFF$text".toByteArray(Charsets.UTF_16LE),
            "\uFEFF$text".toByteArray(Charsets.UTF_16BE),
            text.toByteArray(Charsets.UTF_16LE),
            old.toByteArray(charset("windows-1258")),
            old.toByteArray(),
        )
        for ((i, bytes) in files.withIndex()) {
            out.deleteRecursively()
            val book = open(file("$i.txt", bytes), BookFormat.TXT)
            assertEquals("$i", "<p>Tiếng Việt: ấ ề ộ ữ đ Đ, chữ có dấu.</p>\n<p>Dòng hai</p>", book.html(0))
        }
        // One damaged letter in a long text.
        assertEquals(Charsets.UTF_8, TextEncoding.of((text.repeat(9).toByteArray() + 0xFF.toByte()).inputStream()))
    }

    @Test
    fun joinsLinesThatWereBrokenToFitAPage() {
        val line = "Dòng này dài vừa đủ một trang in và được ngắt ở đây"
        val book = txt("$line\n$line\n$line cuối.\n\n$line\n$line\n  Thụt đầu dòng $line\n$line\n")
        assertEquals("<p>$line $line $line cuối.</p>\n<p>$line $line</p>\n<p>Thụt đầu dòng $line $line</p>", book.html(0))
    }

    @Test
    fun keepsShortLinesApart() {
        assertEquals(6, Regex("<p>").findAll(txt("Trăm năm trong cõi người ta\nChữ tài chữ mệnh khéo là ghét nhau\n\n".repeat(3)).html(0)).count())
    }

    @Test
    fun dividesALongTextWithoutLosingAny() {
        val lines = (1..9000).map { "Đoạn số $it có vài chữ để đọc" }
        val book = txt(lines.joinToString("\n"))
        assertTrue(book.chapters.size > 2)
        assertTrue(book.chapters.all { it.size < 200_000 })
        val all = book.chapters.indices.flatMap { book.html(it).lines() }.map { it.removeSurrounding("<p>", "</p>") }
        assertEquals(lines, all)
        // A file without any line end.
        out.deleteRecursively()
        val words = "chữ ".repeat(100_000).trim()
        val one = txt(words)
        assertEquals(words, one.chapters.indices.flatMap { one.html(it).lines() }.joinToString(" ") { it.removeSurrounding("<p>", "</p>") })
    }

    @Test
    fun onlyRealTextIsText() {
        fun detect(name: String, bytes: ByteArray) = BookFormat.detect(file(name, bytes))
        assertEquals(BookFormat.TXT, detect("a.txt", "Một\ttrang\r\n".toByteArray()))
        assertEquals(BookFormat.TXT, detect("không tên", "Một".toByteArray()))
        val others = mapOf(
            "sao-luu.txt" to Backup().encode().toByteArray(),
            "a.html" to "<!DOCTYPE html><p>a".toByteArray(),
            "a.rtf" to "{\\rtf1 a}".toByteArray(),
            "a.doc" to byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0, 0, 1, 2, 3),
            "a.bin" to ByteArray(500) { it.toByte() },
            "a.pdf" to "hỏng".toByteArray(),
            "rỗng.txt" to ByteArray(0),
        )
        for ((name, bytes) in others) assertEquals(name, BookError.UNSUPPORTED, error { detect(name, bytes) })
        assertEquals(BookError.EMPTY, error { txt(" \n\n ") })
    }

    // ---- FB2

    private val picture = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
    private val base64 = java.util.Base64.getEncoder().encodeToString(picture).chunked(5).joinToString("\r\n ")

    private fun fb2(body: String, encoding: String = "utf-8") = """<?xml version="1.0" encoding="$encoding"?>
        <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
        <description><title-info><genre>sf</genre><author><first-name>Nam</first-name><last-name>Cao</last-name></author><author><nickname>Ẩn danh</nickname></author>
        <book-title>Chí Phèo &amp; bạn</book-title><annotation><p>Giới thiệu <strong>ngắn</strong></p><p>Dòng 2</p></annotation>
        <coverpage><image l:href="#bìa.png"/></coverpage><lang>vi</lang><sequence name="Tủ sách" number="2"/></title-info>
        <src-title-info><book-title>Tên khác</book-title></src-title-info>
        <document-info><author><nickname>người gõ</nickname></author></document-info>
        <publish-info><publisher>NXB Trẻ</publisher><year>1999</year></publish-info></description>
        $body
        <binary id="bìa.png" content-type="image/png">$base64</binary><binary id="thừa.png" content-type="image/png">$base64</binary></FictionBook>"""

    private val fb2 = fb2(
        """<body><title><p>Chí Phèo</p></title><section><title><p>Phần 1</p></title><section id="s"><title><p>Một</p><p>Làng</p></title>
        <epigraph><p>Đề từ</p><text-author>Ai đó</text-author></epigraph>
        <p>Hắn <emphasis>vừa <strong>đi</strong></emphasis> vừa chửi<a l:href="#n1" type="note">[1]</a> <a l:href="http://x.invalid">web</a></p><empty-line/>
        <image l:href="#bìa.png"/><subtitle>* * *</subtitle><poem><stanza><v>Câu thơ</v></stanza></poem>
        <table><tr><th colspan="2">A</th></tr><tr><td>1</td><td>2</td></tr></table></section><section><title><p>Hai</p></title><p>Xem <a l:href="#s">trước</a></p></section></section></body>
        <body name="notes"><title><p>Ghi chú</p></title><section id="n1"><title><p>1</p></title><p>Lời chú</p></section></body>""",
    )

    @Test
    fun readsAnFb2Book() {
        val book = open(file("a.fb2", fb2.toByteArray()), BookFormat.FB2)
        assertEquals("Chí Phèo & bạn", book.title)
        assertEquals("Nam Cao, Ẩn danh", book.author)
        assertEquals("vi", book.language)
        assertEquals(BookAbout("Tủ sách", "2", "NXB Trẻ", 1999, null, emptyList(), "Giới thiệu ngắn\nDòng 2"), book.about)
        assertEquals(listOf("Phần 1", "  Một Làng", "  Hai", "Ghi chú"), book.titles())
        assertEquals(listOf(0, 0, 1, 2), book.toc.map { it.chapter })
        assertArrayEquals(picture, book.files.open(book.coverPath!!)!!.use { it.readBytes() })
        // The picture that nothing shows is left out.
        assertEquals(1, book.files.names.count { it.endsWith(".png") })

        val text = book.html(0)
        assertTrue(text, "<h2 id=\"h1\"><a id=\"a0\"></a>Một<br/>Làng</h2>" in text)
        assertTrue(text, "<p>Hắn <i>vừa <b>đi</b></i> vừa chửi<sup><a href=\"c00002.html#a1\">[1]</a></sup> web</p>" in text)
        assertTrue(text, "<p class=\"c\"><img src=\"${book.coverPath}\"/></p>" in text)
        assertTrue(text, "<p class=\"c\">* * *</p>" in text)
        assertTrue(text, "<th colspan=\"2\"><p>A</p>\n</th>" in text)
        assertEquals("<h2 id=\"h2\">Hai</h2>\n<p>Xem <a href=\"c00000.html#a0\">trước</a></p>", book.html(1))
        assertTrue(book.html(2), "<p><a id=\"a1\"></a><b>1</b></p>\n<p>Lời chú</p>" in book.html(2))
    }

    @Test
    fun looksIntoAnFb2WithoutReadingAll() {
        val file = file("a.fb2", fb2.toByteArray())
        assertEquals("Chí Phèo & bạn" to "Nam Cao, Ẩn danh", Fb2.describe(file))
        assertArrayEquals(picture, Fb2.cover(file))
    }

    @Test
    fun readsFb2InOtherEncodingsAndWithForbiddenCharacters() {
        val text = fb2("<body><section><p>Глава\u0001первая</p></section></body>", "windows-1251").replace(Regex("[^\\x00-\\x7FА-я]"), "?")
        val book = open(file("a.fb2", text.toByteArray(charset("windows-1251"))), BookFormat.FB2)
        assertEquals("<p>Глава первая</p>", book.html(0))
    }

    @Test
    fun damagedFb2IsReported() {
        assertEquals(BookError.CORRUPT, error { open(file("a.fb2", fb2.take(fb2.length * 3 / 4).toByteArray()), BookFormat.FB2) })
        assertEquals(BookError.EMPTY, error { open(file("b.fb2", fb2("<body/>").toByteArray()), BookFormat.FB2) })
    }

    // ---- DOCX

    private fun docx(name: String, body: String, vararg more: Pair<String, String>) = File(folder.root, name).apply {
        val parts = mapOf(
            "[Content_Types].xml" to "<Types/>",
            "_rels/.rels" to """<Relationships><Relationship Id="r" Type="http://x/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            "word/document.xml" to """<w:document xmlns:w="w" xmlns:r="r" xmlns:a="a" xmlns:mc="mc" xmlns:m="m"><w:body>$body</w:body></w:document>""",
            "word/_rels/document.xml.rels" to """<Relationships>
                <Relationship Id="s" Type="http://x/styles" Target="styles.xml"/><Relationship Id="n" Type="http://x/numbering" Target="numbering.xml"/>
                <Relationship Id="f" Type="http://x/footnotes" Target="/word/footnotes.xml"/><Relationship Id="p" Type="http://x/image" Target="media/ảnh.png"/>
                <Relationship Id="e" Type="http://x/image" Target="media/v.emf"/></Relationships>""",
            "word/media/ảnh.png" to "png",
        ) + more
        ZipOutputStream(outputStream()).use { zip ->
            for ((path, text) in parts) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
            }
        }
    }

    private fun p(text: String, properties: String = "") = "<w:p><w:pPr>$properties</w:pPr><w:r><w:t>$text</w:t></w:r></w:p>"

    private val styles = "word/styles.xml" to """<w:styles xmlns:w="w">
        <w:style w:styleId="H1"><w:name w:val="heading 1"/></w:style><w:style w:styleId="H2"><w:name w:val="Heading 2"/><w:basedOn w:val="H1"/></w:style>
        <w:style w:styleId="Mine"><w:name w:val="Của tôi"/><w:basedOn w:val="H1"/></w:style><w:style w:styleId="T"><w:name w:val="Title"/></w:style>
        <w:style w:styleId="L1"><w:basedOn w:val="L2"/></w:style><w:style w:styleId="L2"><w:basedOn w:val="L1"/></w:style></w:styles>"""

    private val numbering = "word/numbering.xml" to """<w:numbering xmlns:w="w"><w:abstractNum w:abstractNumId="0">
        <w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="upperRoman"/><w:lvlText w:val="%1."/></w:lvl>
        <w:lvl w:ilvl="1"><w:start w:val="1"/><w:numFmt w:val="lowerLetter"/><w:lvlText w:val="%1.%2)"/></w:lvl></w:abstractNum>
        <w:abstractNum w:abstractNumId="1"><w:lvl w:ilvl="0"><w:numFmt w:val="bullet"/><w:lvlText w:val=""/></w:lvl></w:abstractNum>
        <w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num><w:num w:numId="2"><w:abstractNumId w:val="1"/></w:num>
        <w:num w:numId="3"><w:abstractNumId w:val="0"/><w:lvlOverride w:ilvl="0"><w:startOverride w:val="1"/></w:lvlOverride></w:num></w:numbering>"""

    private fun list(id: Int, depth: Int) = "<w:numPr><w:ilvl w:val=\"$depth\"/><w:numId w:val=\"$id\"/></w:numPr>"
    private fun style(id: String) = "<w:pStyle w:val=\"$id\"/>"

    @Test
    fun readsHeadingsAndLetters() {
        val file = docx(
            "a.docx",
            p("Tên sách", style("T")) + p("Một", style("H1")) +
                """<w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Đậm </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>nữa</w:t></w:r><w:r><w:rPr><w:b w:val="0"/><w:i/></w:rPr>
                <w:t xml:space="preserve"> nghiêng &lt;</w:t></w:r><w:del><w:r><w:t>xóa</w:t></w:r></w:del><w:r><w:rPr><w:vanish/></w:rPr><w:t>ẩn</w:t></w:r></w:p>""" +
                p("") + p("Mục", style("H2")) + p("Chữ", "<w:jc w:val=\"center\"/>") + p("Hai", style("Mine")) + p("Chương 9") + p("Vòng", style("L1")),
            styles,
        )
        assertEquals(BookFormat.DOCX, BookFormat.detect(file))
        val book = open(file, BookFormat.DOCX)
        assertEquals(listOf("Một", "  Mục", "Hai"), book.titles())
        assertEquals(
            "<h1>Tên sách</h1>\n<h1 id=\"h0\">Một</h1>\n<p><b>Đậm nữa</b><i> nghiêng &lt;</i></p>\n<h2 id=\"h1\">Mục</h2>\n<p class=\"c\">Chữ</p>",
            book.html(0),
        )
        assertEquals("<h1 id=\"h2\">Hai</h1>\n<p>Chương 9</p>\n<p>Vòng</p>", book.html(1))
    }

    @Test
    fun findsChaptersInADocumentWithoutHeadings() {
        val book = open(docx("a.docx", p("Chương 1") + p("A") + p("Chương 2") + p("B")), BookFormat.DOCX)
        assertEquals(listOf("Chương 1", "Chương 2"), book.titles())
        assertEquals(2, book.chapters.size)
    }

    @Test
    fun dividesOneVeryLongParagraph() {
        val book = open(docx("a.docx", "<w:p>" + "<w:r><w:rPr><w:b/></w:rPr><w:t>Một dòng chữ</w:t></w:r><w:r><w:br/></w:r>".repeat(20_000) + "</w:p>"), BookFormat.DOCX)
        assertTrue(book.chapters.size > 2)
        assertEquals(20_000, book.chapters.indices.sumOf { Regex("Một dòng chữ").findAll(book.html(it)).count() })
    }

    @Test
    fun notesWithoutATitleGetOne() {
        val text = fb2("<body><section><p>A</p></section></body><body name=\"notes\"><section id=\"n\"><p>B</p></section></body>")
        assertEquals(listOf("Chú thích"), open(file("a.fb2", text.toByteArray()), BookFormat.FB2).titles())
    }

    @Test
    fun countsLists() {
        val body = p("a", list(1, 0)) + p("b", list(1, 1)) + p("c", list(1, 1)) + p("d", list(1, 0)) + p("e", list(1, 1)) + p("f", list(2, 0)) + p("g", list(3, 0)) + p("h", list(0, 0))
        val html = open(docx("a.docx", body, numbering), BookFormat.DOCX).html(0)
        assertEquals(listOf("I. a", "I.a) b", "I.b) c", "II. d", "II.a) e", "• f", "I. g"), Regex("<li>(.*?)</li>").findAll(html).map { it.groupValues[1] }.toList())
        assertTrue(html.endsWith("<p>h</p>"))
    }

    @Test
    fun readsTablesPicturesAndNotes() {
        fun cell(properties: String, text: String) = "<w:tc><w:tcPr>$properties</w:tcPr>${p(text)}</w:tc>"
        val drawing = "<w:r><mc:AlternateContent><mc:Choice><w:drawing><a:blip r:embed=\"p\"/></w:drawing></mc:Choice><mc:Fallback><w:t>lặp</w:t></mc:Fallback></mc:AlternateContent></w:r>"
        val file = docx(
            "a.docx",
            "<w:tbl><w:tr>${cell("<w:gridSpan w:val=\"2\"/>", "A")}</w:tr><w:tr>${cell("<w:vMerge w:val=\"restart\"/>", "1")}${cell("<w:vMerge/>", "bỏ")}</w:tr></w:tbl>" +
                "<w:p>$drawing</w:p><w:p><w:r><a:blip r:embed=\"e\"/></w:r></w:p>" +
                "<w:p><w:r><w:t>Chữ</w:t></w:r><w:r><w:footnoteReference w:id=\"7\"/></w:r><m:oMath><m:r><m:t>x</m:t></m:r></m:oMath></w:p>" +
                "<w:p><w:hyperlink w:anchor=\"đích\"><w:r><w:t>tới</w:t></w:r></w:hyperlink></w:p><w:p><w:bookmarkStart w:name=\"đích\"/><w:r><w:t>đây</w:t></w:r></w:p>",
            "word/footnotes.xml" to """<w:footnotes xmlns:w="w"><w:footnote w:id="-1"><w:p><w:r><w:t>vạch</w:t></w:r></w:p></w:footnote>
                <w:footnote w:id="7"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:t xml:space="preserve"> Lời chú</w:t></w:r></w:p></w:footnote></w:footnotes>""",
            "docProps/core.xml" to """<cp xmlns:dc="dc"><dc:creator>Admin</dc:creator></cp>""",
        )
        val book = open(file, BookFormat.DOCX)
        val lines = book.html(0).lines()
        assertEquals("<table><tr><td colspan=\"2\"><p>A</p>", lines[0])
        assertFalse("bỏ" in book.html(0))
        assertTrue(book.html(0), "<p class=\"c\"><img src=\"i0.png\"/></p>\n<p><a id=\"a0\"></a>Chữ<sup><a href=\"c00001.html#a1\">1</a></sup></p>" in book.html(0))
        assertTrue(book.html(0), "<p><a href=\"#a2\">tới</a></p>\n<p><a id=\"a2\"></a>đây</p>" in book.html(0))
        assertEquals("<h1 id=\"h0\">Chú thích</h1>\n<p><a id=\"a1\"></a><a href=\"c00000.html#a0\">1</a>. Lời chú</p>", book.html(1))
        assertTrue(book.files.exists("i0.png"))
        // Only the name of the computer's user.
        assertEquals(null, book.author)
    }

    @Test
    fun theSameFileAlwaysGivesTheSameBook() {
        val file = file("a.fb2", fb2.toByteArray())
        val twice = (1..2).map { i ->
            val dir = folder.newFolder("$i")
            BookImporter.prepare(file, dir)
            File(dir, BookImporter.CONTENT).listFiles()!!.sorted().map { it.name to it.readBytes().toList() }
        }
        assertEquals(twice[0], twice[1])
    }

    // ---- In the library

    @Test
    fun scansTakeTextAndWordOnlyWhenAsked() {
        val phone = folder.newFolder("phone")
        val store = BookStore(File(folder.root, "books"))
        val scanner = LibraryScanner(store)
        File(phone, "a.fb2").writeText(fb2)
        File(phone, "ghi chú.txt").writeText("Một")
        docx("w.docx", p("Hai")).renameTo(File(phone, "w.docx"))
        ZipOutputStream(File(phone, "b.fb2.zip").outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("b.fb2"))
            zip.write(fb2.replace("Chí Phèo &amp; bạn", "Lão Hạc").toByteArray())
        }
        assertEquals(LibraryScanner.Result(2, 0, 0), scanner.scan(phone))
        assertEquals(listOf("Chí Phèo & bạn", "Lão Hạc"), store.list().map { it.title })
        assertEquals(LibraryScanner.Result(2, 0, 0), scanner.scan(phone, withDocuments = true))
        val books = store.list().associateBy { it.formatName }
        assertEquals(setOf("FB2", "TXT", "DOCX"), books.keys)
        assertEquals("ghi chú", books.getValue("TXT").title)
        for (book in store.list()) {
            assertFalse(book.isReady || book.isComic)
            val ready = store.prepare(book)
            assertTrue(ready.isReady && !ready.hasPages)
            assertTrue(ready.openFiles().use(TextBookParser::parse).chapters.isNotEmpty())
        }
        // Books that are there already stay when documents are no longer taken.
        assertEquals(LibraryScanner.Result(0, 0, 0), scanner.scan(phone))
        assertEquals(4, store.list().size)
    }

    @Test
    fun copiesATextIntoTheApp() {
        val book = BookStore(File(folder.root, "books")).add("Truyện.txt") { "Chương 1\nA".byteInputStream() }
        assertEquals("Truyện", book.title)
        assertEquals(listOf("content", "meta.properties"), book.dir.list()!!.sorted())
    }
}
