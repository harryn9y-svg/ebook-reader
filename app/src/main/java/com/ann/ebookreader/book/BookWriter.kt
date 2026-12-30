package com.ann.ebookreader.book

import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Writes a book that is read from a file of another kind into [dir], in the layout of an unpacked Kindle book:
 * small chapter files and a content.opf that lists them. Only the chapter being written is in memory.
 *
 * Highlights and reading places are kept by chapter file and position in it. So the same input must always
 * give the same files, also in later versions of the app.
 */
internal class BookWriter(private val dir: File) {

    class Info(
        val title: String? = null,
        val authors: List<String> = emptyList(),
        val language: String? = null,
        val series: String? = null,
        val volume: String? = null,
        val publisher: String? = null,
        val date: String? = null,
        val description: String? = null,
        /** Name of a file given out by [picture]. */
        val cover: String? = null,
    )

    private class Heading(
        val html: String,
        val title: String,
        val rank: Int,
        val inToc: Boolean,
        val startsPage: Boolean,
        val isGuess: Boolean,
        val anchors: String,
        var isReal: Boolean = true,
    )

    private class TocMark(val title: String, val rank: Int, val target: String)

    private val page = StringBuilder()
    private var pages = 0
    private var hasBody = false
    private var nested = 0

    /** Held back until something follows: only then a guess is known to be right. */
    private val headings = ArrayList<Heading>()
    private val toc = ArrayList<TocMark>()
    private val pictures = LinkedHashMap<String, String>()

    /** Numbers for the ids in the source, which may hold any character. */
    private val ids = HashMap<String, Int>()
    private val anchors = LinkedHashSet<Int>()
    private val pageOfId = HashMap<Int, Int>()
    private val linking = ArrayList<Int>()

    /** Marks the place of the next paragraph or heading. */
    fun anchor(id: String) {
        anchors += number(id)
    }

    /** The opening tag of a link to the place marked as [id], which may still come. */
    fun linkTo(id: String): String = "<a href=\"#a${number(id)}\">"

    private fun number(id: String) = ids.getOrPut(id) { ids.size }

    /** A name for the picture called [source], always the same one. */
    fun picture(source: String): String = pictures.getOrPut(source) {
        val type = source.substringAfterLast('.', "").lowercase().takeIf(PICTURES::contains) ?: "jpg"
        "i${pictures.size}.$type"
    }

    fun hasPicture(source: String) = source in pictures

    fun paragraph(html: String, style: String? = null) = block("p", style, html)

    /** One line of a list. The sign or number in front is part of the [html]. */
    fun item(html: String, level: Int) {
        begin("<ul class=\"l${level.coerceIn(0, 5)}\">")
        block("li", null, html)
        end("</ul>")
    }

    /** Room between two parts of the text, not at the start of one. */
    fun gap() {
        if (hasBody && headings.isEmpty()) page.append("<p>\u00A0</p>\n")
    }

    /** Opens an element with other blocks in it. The chapter is not divided before it is closed. */
    fun begin(tag: String) {
        writeHeadings()
        if (nested == 0) divideLong()
        nested++
        page.append(tag)
    }

    fun end(tag: String) {
        nested--
        page.append(tag).append('\n')
    }

    /**
     * [rank] 0 is the highest. A guess turns out to be wrong when another one of the same or a higher rank
     * follows at once: then it was a line of a printed table of contents.
     */
    fun heading(html: String, title: String, rank: Int, inToc: Boolean = true, startsPage: Boolean = true, isGuess: Boolean = false) {
        if (isGuess) headings.forEach { if (it.isGuess && it.rank >= rank) it.isReal = false }
        headings += Heading(html, title, rank, inToc, startsPage, isGuess, takeAnchors())
    }

    private fun block(tag: String, style: String?, html: String) {
        writeHeadings()
        if (nested == 0) divideLong()
        page.append('<').append(tag)
        if (style != null) page.append(" class=\"").append(style).append('"')
        page.append('>').append(takeAnchors().also(::noteAnchors)).append(html).append("</").append(tag).append(">\n")
        hasBody = true
    }

    private fun takeAnchors(): String = anchors.joinToString("") { "<a id=\"a$it\"></a>" }.also { anchors.clear() }

    private fun noteAnchors(html: String) = ANCHOR.findAll(html).forEach { pageOfId.putIfAbsent(it.groupValues[1].toInt(), pages) }

    private fun writeHeadings() {
        if (headings.isEmpty()) return
        val all = headings.toList()
        headings.clear()
        for (h in all) {
            if (!h.isReal) {
                noteAnchors(h.anchors)
                page.append("<p>").append(h.anchors).append(h.html).append("</p>\n")
                hasBody = true
                continue
            }
            val isTime = if (h.startsPage && pages < MANY_PAGES) hasBody else page.length >= FEW
            if (nested == 0 && isTime) divide()
            noteAnchors(h.anchors)
            val tag = "h${(h.rank + 1).coerceIn(1, 6)}"
            page.append('<').append(tag)
            if (h.inToc) {
                val id = "h${toc.size}"
                page.append(" id=\"").append(id).append('"')
                toc += TocMark(h.title, h.rank, "${name(pages)}#$id")
            }
            page.append('>').append(h.anchors).append(h.html).append("</").append(tag).append(">\n")
        }
    }

    private fun divideLong() {
        if (page.length >= MUCH) divide()
    }

    private fun divide() {
        if (page.isEmpty()) return
        if ("<a href=\"#" in page) linking += pages
        File(dir, name(pages)).writeText("$HEAD$page$TAIL")
        pages++
        page.setLength(0)
        hasBody = false
    }

    fun finish(info: Info = Info()) {
        writeHeadings()
        divide()
        if (pages == 0) throw BookException(BookError.EMPTY)
        linking.forEach(::completeLinks)
        writeToc()
        writePackage(info)
    }

    /** Where a link leads is known only when all is written. */
    private fun completeLinks(from: Int) {
        val file = File(dir, name(from))
        file.writeText(
            LINK.replace(file.readText()) { m ->
                val to = pageOfId[m.groupValues[1].toInt()]
                if (to == null || to == from) m.value else "<a href=\"${name(to)}#a${m.groupValues[1]}\">"
            },
        )
    }

    private fun writeToc() = File(dir, TOC).bufferedWriter().use { out ->
        out.write("<ncx><navMap>")
        val open = ArrayList<Int>()
        for (mark in toc) {
            while (open.isNotEmpty() && open.last() >= mark.rank) {
                open.removeAt(open.size - 1)
                out.write("</navPoint>")
            }
            open += mark.rank
            out.write("<navPoint><navLabel><text>${escape(mark.title)}</text></navLabel><content src=\"${mark.target}\"/>\n")
        }
        repeat(open.size) { out.write("</navPoint>") }
        out.write("</navMap></ncx>")
    }

    private fun writePackage(info: Info) = File(dir, "content.opf").bufferedWriter().use { out ->
        fun tag(name: String, text: String?) {
            if (!text.isNullOrBlank()) out.write("<dc:$name>${escape(text)}</dc:$name>\n")
        }
        fun meta(name: String, text: String?) {
            if (!text.isNullOrBlank()) out.write("<meta name=\"$name\" content=\"${escape(text)}\"/>\n")
        }
        val names = pictures.values.filter { File(dir, it).isFile }
        out.write("<package xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><metadata>\n")
        tag("title", info.title)
        info.authors.forEach { tag("creator", it) }
        tag("language", info.language)
        tag("publisher", info.publisher)
        tag("date", info.date)
        // Read as HTML there.
        tag("description", info.description?.let(::escape)?.replace("\n", "<br/>"))
        meta("calibre:series", info.series)
        if (info.series != null) meta("calibre:series_index", info.volume)
        meta("cover", info.cover?.takeIf(names::contains))
        out.write("</metadata><manifest><item id=\"ncx\" href=\"$TOC\" media-type=\"application/x-dtbncx+xml\"/>\n")
        for (i in 0 until pages) out.write("<item id=\"c$i\" href=\"${name(i)}\" media-type=\"application/xhtml+xml\"/>\n")
        for (name in names) out.write("<item id=\"$name\" href=\"$name\" media-type=\"image/${name.substringAfterLast('.')}\"/>\n")
        out.write("</manifest><spine toc=\"ncx\">")
        for (i in 0 until pages) out.write("<itemref idref=\"c$i\"/>")
        out.write("</spine></package>")
    }

    private fun name(page: Int) = "c%05d.html".format(Locale.ROOT, page)

    companion object {
        val PICTURES = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

        /** Characters in a chapter file, beyond which it is divided. The reader loads a file as a whole. */
        private const val MUCH = 100_000

        /** With very many chapters, short ones share a file. */
        private const val MANY_PAGES = 1500
        private const val FEW = 32_000

        private const val TOC = "toc.ncx"
        private val ANCHOR = Regex("<a id=\"a(\\d+)\">")
        private val LINK = Regex("<a href=\"#a(\\d+)\">")

        private const val STYLE = "h1,h2,h3,h4,h5,h6,.c{text-align:center}.r{text-align:right}.i{font-style:italic}" +
            "blockquote{margin:1em 0 1em 1.5em}.v{margin:1em 0 1em 1.5em}ul{list-style:none;margin:0;padding:0}" +
            ".l1{margin-left:1.2em}.l2{margin-left:2.4em}.l3{margin-left:3.6em}.l4{margin-left:4.8em}.l5{margin-left:6em}" +
            "table{border-collapse:collapse;margin:1em 0}td,th{border:1px solid #999;padding:.2em .4em;vertical-align:top}td p,th p{margin:0}"
        private const val HEAD = "<html><head><style>$STYLE</style></head><body>\n"
        private const val TAIL = "</body></html>"

        fun escape(text: CharSequence): String {
            if (text.none { it == '&' || it == '<' || it == '>' || it == '"' }) return text.toString()
            return buildString(text.length + 16) {
                for (c in text) {
                    when (c) {
                        '&' -> append("&amp;")
                        '<' -> append("&lt;")
                        '>' -> append("&gt;")
                        '"' -> append("&quot;")
                        else -> append(c)
                    }
                }
            }
        }

        /** Runs [write] and names what went wrong with a damaged file. */
        inline fun write(dir: File, write: (BookWriter) -> Unit) = try {
            write(BookWriter(dir))
        } catch (e: BookException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw BookException(BookError.CORRUPT, e)
        }
    }
}
