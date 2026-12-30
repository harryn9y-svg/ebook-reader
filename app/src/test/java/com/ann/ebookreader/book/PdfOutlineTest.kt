package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.DeflaterOutputStream

class PdfOutlineTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Three pages in a nested tree; a title in UTF-16, an escaped one, a named and a remote destination. */
    private val objects = mapOf(
        1 to "<< /Type /Catalog /Pages 2 0 R /Outlines 7 0 R /Names << /Dests << /Kids [12 0 R] >> >> >>",
        2 to "<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 3 >>",
        3 to "<< /Type /Page /Parent 2 0 R >>",
        4 to "<< /Type /Pages /Parent 2 0 R /Kids [5 0 R 6 0 R] /Count 2 >>",
        5 to "<< /Type /Page /Parent 4 0 R >>",
        6 to "<< /Type /Page /Parent 4 0 R >>",
        7 to "<< /First 8 0 R /Last 11 0 R >>",
        8 to "<< /Title <FEFF004D01B00061> /Dest [3 0 R /XYZ 0 700 null] /Next 10 0 R /First 9 0 R >> % Mưa",
        9 to "<< /Title (1.1 \\(a\\)\\040b) /A << /S /GoTo /D (two) >> >>",
        10 to "<< /Title (Web) /A << /S /URI /URI (https://example.com) >> /Next 11 0 R >>",
        // Points back to the start: must not go round forever.
        11 to "<< /Title (End) /Dest [6 0 R /Fit] /Next 8 0 R >>",
        12 to "<< /Limits [(one) (two)] /Names [(one) [3 0 R /Fit] (two) << /D [5 0 R /Fit] >>] >>",
    )
    private val expected = listOf(TocEntry("Mưa", 0, "", 0), TocEntry("1.1 (a) b", 1, "", 1), TocEntry("End", 2, "", 0))

    private fun file(bytes: ByteArray) = File(folder.root, "a.pdf").apply { writeBytes(bytes) }

    private fun classic(trailer: String = ""): ByteArray {
        val out = StringBuilder("%PDF-1.4\n")
        val places = objects.map { (number, body) -> out.length.also { out.append("$number 0 obj\n$body\nendobj\n") } }
        val xref = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        places.forEach { out.append("%010d 00000 n \n".format(it)) }
        out.append("trailer\n<< /Size 13 /Root 1 0 R $trailer >>\nstartxref\n$xref\n%%EOF\n")
        return out.toString().toByteArray(Charsets.ISO_8859_1)
    }

    /** The way newer files are written: objects and their table compressed in streams. */
    private fun compressed(): ByteArray {
        fun deflate(bytes: ByteArray) = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o).use { it.write(bytes) } }.toByteArray()
        val out = ByteArrayOutputStream()
        fun stream(number: Int, dict: String, data: ByteArray): Int {
            val at = out.size()
            out.write("$number 0 obj\n<< $dict /Filter /FlateDecode /Length ${data.size} >>\nstream\r\n".toByteArray())
            out.write(data)
            out.write("\nendstream\nendobj\n".toByteArray())
            return at
        }
        out.write("%PDF-1.5\n".toByteArray())
        val bodies = StringBuilder()
        val head = objects.map { (number, body) -> "$number ${bodies.length}".also { bodies.append(body.substringBefore('%')).append(' ') } }.joinToString(" ", postfix = " ")
        val container = stream(20, "/Type /ObjStm /N ${objects.size} /First ${head.length}", deflate((head + bodies).toByteArray()))
        val rows = objects.keys.mapIndexed { i, _ -> byteArrayOf(2, 0, 20, i.toByte()) } + byteArrayOf(1, (container shr 8).toByte(), container.toByte(), 0)
        // Each row stored as the difference to the one above.
        val table = ByteArrayOutputStream()
        rows.forEachIndexed { i, row ->
            table.write(2)
            row.forEachIndexed { k, b -> table.write(b - (if (i > 0) rows[i - 1][k] else 0)) }
        }
        val dict = "/Type /XRef /Size 22 /Root 1 0 R /W [1 2 1] /Index [1 12 20 1] /DecodeParms << /Predictor 12 /Columns 4 >>"
        val xref = stream(21, dict, deflate(table.toByteArray()))
        out.write("startxref\n$xref\n%%EOF".toByteArray())
        return out.toByteArray()
    }

    @Test
    fun readsTitlesPagesAndDepth() {
        assertEquals(expected, PdfOutline.read(file(classic())))
    }

    @Test
    fun readsCompressedFiles() {
        assertEquals(expected, PdfOutline.read(file(compressed())))
    }

    @Test
    fun givesNothingWhenItCannotRead() {
        assertEquals(emptyList<TocEntry>(), PdfOutline.read(file(classic("/Encrypt 5 0 R"))))
        assertEquals(emptyList<TocEntry>(), PdfOutline.read(file(ByteArray(0))))
        val whole = compressed()
        for (cut in listOf(10, whole.size / 2, whole.size - 12)) {
            assertEquals(emptyList<TocEntry>(), PdfOutline.read(file(whole.copyOf(cut))))
        }
        // Damage in the middle may cost entries, never the app.
        for (at in whole.indices step 7) PdfOutline.read(file(whole.copyOf().also { it[at] = 0x3C }))
    }
}
