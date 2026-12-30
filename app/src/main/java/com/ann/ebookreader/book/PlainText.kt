package com.ann.ebookreader.book

import com.ann.ebookreader.backup.Backup
import java.io.File
import java.io.Reader
import java.nio.charset.Charset
import java.text.Normalizer

/** Text files. They have no title and no marks for chapters, so those are found by how they are written. */
internal object PlainText {

    private val OTHERS = listOf("<!doctype", "<html", "<?xml", "{\\rtf", "%!ps")

    /** Whether a file that begins with [head] holds text to read, and is not something else that is written as text. */
    fun isText(head: ByteArray): Boolean {
        if (head.isEmpty()) return false
        if (TextEncoding.byMark(head) == null && TextEncoding.wide(head) == null) {
            val strange = head.count { it in 0..31 && it.toInt().toChar() !in "\t\n\r\u000C\u001A\u001B" }
            if (strange * 200 > head.size) return false
        }
        val start = String(head, Charsets.ISO_8859_1).replace("\u0000", "").trimStart('\u00EF', '\u00BB', '\u00BF', '\u00FF', '\u00FE', ' ', '\n', '\r', '\t')
        return OTHERS.none { start.startsWith(it, ignoreCase = true) } && !Backup.isBackup(start)
    }

    fun convert(file: File, dir: File) = BookWriter.write(dir) { writer ->
        val head = Phone.open(file).use { it.channel.bytes(0, minOf(it.channel.size(), 4096L).toInt()) }
        val charset = TextEncoding.byMark(head)?.first ?: TextEncoding.wide(head) ?: Phone.open(file).use(TextEncoding::of)
        val isWrapped = Phone.open(file).use { isWrapped(it.reader(charset)) }
        val paragraph = StringBuilder()
        fun write() {
            if (paragraph.isEmpty()) return
            val text = paragraph.toString()
            paragraph.setLength(0)
            val html = BookWriter.escape(text)
            val rank = ChapterLines.rank(text)
            when {
                rank != null -> writer.heading(html, text, rank, isGuess = true)
                text.none(Char::isLetterOrDigit) -> writer.paragraph(html, "c")
                else -> writer.paragraph(html)
            }
        }
        read(file, charset) { raw ->
            val line = clean(raw)
            if (!isWrapped || line.isEmpty() || isIndented(raw) || paragraph.length > LONG) write()
            if (line.isNotEmpty()) {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(line)
            }
            true
        }
        write()
        writer.finish()
    }

    private fun read(file: File, charset: Charset, use: (String) -> Boolean) = Phone.open(file).use { lines(it.reader(charset), use) }

    /** Until [use] says that it is enough. A file may hold a whole book in one line, which is cut then. */
    internal fun lines(reader: Reader, use: (String) -> Boolean) {
        val buffer = CharArray(16 * 1024)
        val line = StringBuilder()
        var afterReturn = false
        while (true) {
            val n = reader.read(buffer)
            if (n < 0) break
            for (i in 0 until n) {
                val c = buffer[i]
                val isEnd = c == '\n' || c == '\r' || c == '\u000C' || c == '\u2028' || c == '\u2029'
                if (isEnd || (line.length >= LONG && c.isWhitespace()) || (line.length >= LONG * 2 && !c.isLowSurrogate())) {
                    // Windows ends a line with two characters.
                    if (!(c == '\n' && afterReturn) && !use(line.toString())) return
                    line.setLength(0)
                    if (!isEnd) line.append(c)
                } else {
                    line.append(c)
                }
                afterReturn = c == '\r'
            }
        }
        if (line.isNotEmpty()) use(line.toString())
    }

    /** Letters may be written with their accents apart, which no search would find. */
    private fun clean(line: String): String {
        val text = line.filterNot { it == '\uFEFF' || (it < ' ' && it != '\t') }.replace('\t', ' ').trim()
        return if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) text else Normalizer.normalize(text, Normalizer.Form.NFC)
    }

    private fun isIndented(line: String) = line.startsWith("  ") || line.startsWith('\t') || line.startsWith('\u3000') || line.startsWith("\u00A0")

    /** True when the lines were broken to fit a page, and only an empty line or an indent begins a paragraph. */
    internal fun isWrapped(reader: Reader): Boolean {
        var count = 0
        var long = 0
        var followed = 0
        var length = 0L
        var before = 0
        lines(reader) { raw ->
            val size = raw.trim().length
            if (size > 0) {
                count++
                if (size > WIDEST) long++
                if (before > 0 && !isIndented(raw)) {
                    followed++
                    length += before
                }
            }
            before = size
            count < LOOKED_AT
        }
        val begun = count - followed
        return count >= 5 && long * 50 <= count && followed * 2 > count && length >= followed * 45L && begun * 60 >= count
    }

    private const val LONG = 8000
    private const val WIDEST = 100
    private const val LOOKED_AT = 5000
}
