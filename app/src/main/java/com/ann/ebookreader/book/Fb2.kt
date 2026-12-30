package com.ann.ebookreader.book

import com.ann.ebookreader.book.BookWriter.Companion.escape
import org.xml.sax.Attributes
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Base64

/** FictionBook 2: one XML file with the text, and the pictures as text at its end. */
internal object Fb2 {

    /** [head] is the start of the file, read byte by byte. */
    fun isFb2(head: String) = head.replace("\u0000", "").contains("<FictionBook")

    fun convert(file: File, dir: File) = BookWriter.write(dir) { writer ->
        val events = Content(writer, dir)
        try {
            Phone.open(file).use { XmlEvents.read(it, events) }
        } finally {
            events.close()
        }
        writer.finish(events.info())
    }

    /** Title and author only. */
    fun describe(file: File): Pair<String?, String?> {
        val events = Description()
        Phone.open(file).use { XmlEvents.read(it, events) }
        return events.title to events.authors.joinToString(", ").ifEmpty { null }
    }

    fun cover(file: File): ByteArray? {
        val events = Cover()
        Phone.open(file).use { XmlEvents.read(it, events) }
        return events.bytes.toByteArray().takeIf { it.isNotEmpty() }
    }

    private fun Attributes.target(): String? = plain("href")?.takeIf { it.startsWith("#") }?.drop(1)

    /** What the file tells about the book, at its start. */
    private open class Description : XmlEvents() {
        var title: String? = null
        val authors = ArrayList<String>()
        var cover: String? = null
        private var language: String? = null
        private var series: String? = null
        private var volume: String? = null
        private var publisher: String? = null
        private var year: String? = null
        private val about = ArrayList<String>()

        /** The part of the description it is in. Others tell about the original or the file. */
        private var part: String? = null
        private var inAbout = false
        private val name = LinkedHashMap<String, String>()
        private val word = StringBuilder()

        override fun start(name: String, attributes: Attributes) {
            if (name == "title-info" || name == "publish-info") part = name
            if (part == null) return
            when (name) {
                "author" -> this.name.clear()
                "annotation" -> inAbout = true
                "image" -> if (cover == null && !inAbout) cover = attributes.target()
                "sequence" -> if (series == null) {
                    series = attributes.plain("name")?.trim()?.ifEmpty { null }
                    volume = attributes.plain("number")?.trim()
                }
            }
            if (!inAbout || name == "p") word.setLength(0)
        }

        override fun text(chars: CharArray, from: Int, count: Int) {
            if (part != null) word.append(chars, from, count)
        }

        override fun end(name: String) {
            if (name == "description") return onDescribed()
            val text = word.toString().replace(SPACES, " ").trim().ifEmpty { null }
            when (part) {
                "title-info" -> when (name) {
                    "annotation" -> inAbout = false
                    "p", "v", "subtitle" -> if (inAbout) text?.let(about::add)
                    "book-title" -> title = title ?: text
                    "lang" -> language = text
                    "first-name", "middle-name", "last-name", "nickname" -> text?.let { this.name[name] = it }
                    "author" -> {
                        val full = listOf("first-name", "middle-name", "last-name").mapNotNull(this.name::get).joinToString(" ")
                        full.ifEmpty { this.name["nickname"] }?.let(authors::add)
                    }
                }
                "publish-info" -> when (name) {
                    "publisher" -> publisher = text
                    "year" -> year = text
                }
            }
            if (name == part) part = null
        }

        protected open fun onDescribed(): Unit = stop()

        fun info(cover: String?) = BookWriter.Info(title, authors, language, series, volume, publisher, year, about.joinToString("\n").ifEmpty { null }, cover)
    }

    private class Cover : Description() {
        val bytes = ByteArrayOutputStream()
        private var picture: Base64Stream? = null

        override fun onDescribed() {
            if (cover == null) stop()
        }

        override fun start(name: String, attributes: Attributes) {
            if (name == "binary" && attributes.plain("id") == cover) picture = Base64Stream(bytes) else super.start(name, attributes)
        }

        override fun text(chars: CharArray, from: Int, count: Int) {
            picture?.add(chars, from, count) ?: super.text(chars, from, count)
        }

        override fun end(name: String) {
            picture?.let {
                it.finish()
                stop()
            }
            super.end(name)
        }
    }

    private class Content(private val writer: BookWriter, private val dir: File) : Description() {
        private var isDescribed = false

        /** Names of the open elements. */
        private val path = ArrayList<String>()
        private var sections = 0
        private var isNotes = false
        private var isNotesTitled = false

        /** The paragraph being read, or null between two. */
        private var line: StringBuilder? = null
        private var plain = StringBuilder()
        private val ends = ArrayList<String>()

        private class Title(val html: ArrayList<String> = ArrayList(), val text: ArrayList<String> = ArrayList())

        private var heading: Title? = null
        private var picture: Base64Stream? = null
        private var pictureFile: OutputStream? = null

        fun info() = info(cover?.let(writer::picture))

        override fun onDescribed() {
            isDescribed = true
            // Named first, so that it is kept when nothing in the text shows it.
            cover?.let(writer::picture)
        }

        override fun start(name: String, attributes: Attributes) {
            if (name == "binary") return startPicture(attributes)
            if ("body" !in path && name != "body") return if (isDescribed) Unit else super.start(name, attributes)
            path += name
            if (isNotes && !isNotesTitled && (name == "title" || name == "section")) {
                isNotesTitled = true
                if (name == "section") writer.heading(Docx.NOTES, Docx.NOTES, 0)
            }
            attributes.plain("id")?.let(writer::anchor)
            when (name) {
                "body" -> {
                    isNotes = attributes.plain("name") != null
                    isNotesTitled = false
                    sections = 0
                }
                "section" -> sections++
                "title" -> heading = Title()
                "p", "v", "subtitle", "text-author" -> startLine()
                "cite", "epigraph", "annotation" -> writer.begin("<blockquote>")
                "poem", "stanza" -> writer.begin(if (name == "poem") "<div class=\"v\">" else "<div>")
                "table", "tr" -> writer.begin("<$name>")
                "td", "th" -> {
                    writer.begin("<$name${span("colspan", attributes)}${span("rowspan", attributes)}>")
                    startLine()
                }
                "empty-line" -> if (heading == null) writer.gap()
                "image" -> attributes.target()?.let { id ->
                    val html = "<img src=\"${writer.picture(id)}\"/>"
                    line?.append(html) ?: writer.paragraph(html, "c")
                }
                "a" -> {
                    val target = attributes.target()
                    val isNote = attributes.plain("type") == "note"
                    open(if (target == null) "" else (if (isNote) "<sup>" else "") + writer.linkTo(target), if (target == null) "" else if (isNote) "</a></sup>" else "</a>")
                }
                else -> INLINE[name]?.let { open("<$it>", "</$it>") }
            }
        }

        private fun span(name: String, attributes: Attributes): String =
            attributes.plain(name)?.toIntOrNull()?.takeIf { it in 2..100 }?.let { " $name=\"$it\"" }.orEmpty()

        private fun open(tag: String, end: String) {
            line?.append(tag)
            ends += end
        }

        private fun startLine() {
            line = StringBuilder()
            plain = StringBuilder()
        }

        override fun text(chars: CharArray, from: Int, count: Int) {
            picture?.let { return it.add(chars, from, count) }
            if (!isDescribed) return super.text(chars, from, count)
            val line = line ?: return
            line.append(escape(String(chars, from, count)))
            plain.append(chars, from, count)
        }

        override fun end(name: String) {
            if (name == "binary") return endPicture()
            if (path.isEmpty()) return if (isDescribed) Unit else super.end(name)
            path.removeAt(path.size - 1)
            when (name) {
                "section" -> sections--
                "title" -> endTitle()
                "p", "v", "subtitle", "text-author" -> endLine(name)
                "cite", "epigraph", "annotation" -> writer.end("</blockquote>")
                "poem", "stanza" -> writer.end("</div>")
                "table", "tr" -> writer.end("</$name>")
                "td", "th" -> {
                    endLine(name)
                    writer.end("</$name>")
                }
                "a" -> closeInline()
                else -> if (name in INLINE) closeInline()
            }
        }

        private fun closeInline() {
            val end = ends.removeAt(ends.size - 1)
            line?.append(end)
        }

        private fun endLine(name: String) {
            val html = line?.toString()?.trim() ?: return
            line = null
            val text = plain.toString().replace(SPACES, " ").trim()
            if (text.isEmpty() && "<img" !in html) return
            val heading = heading
            when {
                heading != null -> {
                    heading.html += html
                    if (text.isNotEmpty()) heading.text += text
                }
                name == "subtitle" && text.any(Char::isLetterOrDigit) -> writer.heading(html, text, SUBTITLE, inToc = false, startsPage = false)
                name == "subtitle" || text.none(Char::isLetterOrDigit) -> writer.paragraph(html, "c")
                name == "text-author" -> writer.paragraph(html, "r i")
                else -> writer.paragraph(html)
            }
        }

        private fun endTitle() {
            val lines = heading ?: return
            heading = null
            if (lines.html.isEmpty()) return
            val html = lines.html.joinToString("<br/>")
            val text = lines.text.joinToString(" ")
            when (path.lastOrNull()) {
                // Of the book itself, or of all notes.
                "body" -> writer.heading(html, text, 0, inToc = isNotes && text.isNotEmpty())
                "section" ->
                    // The number of a note.
                    if (isNotes) writer.paragraph("<b>$html</b>")
                    else writer.heading(html, text, sections - 1, inToc = text.isNotEmpty(), startsPage = sections <= 2)
                else -> writer.paragraph("<b>$html</b>", "c")
            }
        }

        private fun startPicture(attributes: Attributes) {
            val id = attributes.plain("id") ?: return
            if (!writer.hasPicture(id)) return
            pictureFile = File(dir, writer.picture(id)).outputStream().buffered().also { picture = Base64Stream(it) }
        }

        private fun endPicture() {
            picture?.finish()
            close()
        }

        /** The file of a picture that was cut off stays open otherwise. */
        fun close() {
            pictureFile?.close()
            picture = null
            pictureFile = null
        }
    }

    /** Decodes what comes in pieces of any length. */
    private class Base64Stream(private val out: OutputStream) {
        private val waiting = ByteArray(8 * 1024)
        private var size = 0

        fun add(chars: CharArray, from: Int, count: Int) {
            for (i in from until from + count) {
                val c = chars[i]
                if (c !in 'A'..'Z' && c !in 'a'..'z' && c !in '0'..'9' && c != '+' && c != '/') continue
                waiting[size++] = c.code.toByte()
                if (size == waiting.size) write()
            }
        }

        fun finish() {
            // A single letter left over says nothing.
            if (size % 4 == 1) size--
            write()
        }

        private fun write() {
            out.write(Base64.getDecoder().decode(waiting.copyOf(size)))
            size = 0
        }
    }

    private val INLINE = mapOf("strong" to "b", "emphasis" to "i", "strikethrough" to "s", "sub" to "sub", "sup" to "sup", "code" to "code")
    private val SPACES = Regex("\\s+")
    private const val SUBTITLE = 3
}
