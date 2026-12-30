package com.ann.ebookreader.book

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipIndexTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val text = ByteArray(100_000) { (it * it / 7 % 50).toByte() }

    private fun zip(names: List<String>, charset: java.nio.charset.Charset = Charsets.UTF_8, comment: String? = null): File =
        folder.newFile().also { file ->
            ZipOutputStream(file.outputStream(), charset).use { zip ->
                zip.setComment(comment)
                for ((i, name) in names.withIndex()) {
                    val entry = ZipEntry(name)
                    if (i % 2 == 1) {
                        entry.method = ZipEntry.STORED
                        entry.size = text.size.toLong()
                        entry.crc = CRC32().apply { update(text) }.value
                    }
                    zip.putNextEntry(entry)
                    if (!name.endsWith("/")) zip.write(text)
                    zip.closeEntry()
                }
            }
        }

    private fun ZipBookFiles.bytes(name: String) = open(name)!!.use { it.readBytes() }

    @Test
    fun readsPackedAndPlainEntries() {
        ZipBookFiles(zip(listOf("chương 1.html", "b.jpg", "thư mục/"), comment = "PK ghi chú")).use { files ->
            assertEquals(listOf("chương 1.html", "b.jpg"), files.names)
            for (name in files.names) {
                assertEquals(text.size.toLong(), files.size(name))
                assertArrayEquals(text, files.bytes(name))
            }
            assertNull(files.open("không có"))
        }
    }

    @Test
    fun readsNamesOfOldPrograms() {
        ZipBookFiles(zip(listOf("caf\u00e9 1.jpg", "caf\u00e9 2.jpg"), Charsets.ISO_8859_1)).use { files ->
            assertEquals(listOf("caf\u00e9 1.jpg", "caf\u00e9 2.jpg"), files.names)
            assertArrayEquals(text, files.bytes(files.names[1]))
        }
    }

    @Test
    fun findsAnArchiveBehindSomethingElse() {
        val moved = folder.newFile().apply { writeBytes(ByteArray(777) { 1 } + zip(listOf("a", "b")).readBytes()) }
        ZipBookFiles(moved).use { files -> for (name in files.names) assertArrayEquals(text, files.bytes(name)) }
    }

    @Test
    fun saysWhenAFileIsDamaged() {
        val good = zip(listOf("a", "b")).readBytes()
        for (bytes in listOf(ByteArray(0), ByteArray(500), good.copyOf(good.size - 40), good.copyOfRange(good.size / 2, good.size))) {
            val file = folder.newFile().apply { writeBytes(bytes) }
            val error = assertThrows(BookException::class.java) { ZipBookFiles(file).use { files -> files.names } }
            assertTrue(error.error == BookError.CORRUPT)
        }
    }
}
