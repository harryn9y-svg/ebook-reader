package com.ann.ebookreader.book

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

data class Chapter(val path: String, val size: Long)

data class TocEntry(val title: String, val chapter: Int, val fragment: String, val depth: Int)

/** An EPUB, or a Kindle book unpacked to the same layout. */
class TextBook(
    val files: BookFiles,
    val title: String?,
    val author: String?,
    val language: String?,
    val coverPath: String?,
    val chapters: List<Chapter>,
    val toc: List<TocEntry>,
    val about: BookAbout,
)

object TextBookParser {

    fun parse(files: BookFiles): TextBook = try {
        parsePackage(files)
    } catch (e: BookException) {
        throw e
    } catch (e: Exception) {
        throw BookException(BookError.CORRUPT, e)
    }

    /** Title and author only, for looking through many books quickly. */
    fun describe(files: BookFiles): Pair<String?, String?> = try {
        checkDrm(files)
        val opf = files.xml(packagePath(files))
        opf.text("title") to opf.authors()
    } catch (e: BookException) {
        throw e
    } catch (e: Exception) {
        throw BookException(BookError.CORRUPT, e)
    }

    /** Where the cover is, without going through the chapters. */
    fun cover(files: BookFiles): String? = try {
        checkDrm(files)
        val opfPath = packagePath(files)
        val opf = files.xml(opfPath)
        cover(files, opf, items(opfPath, opf))
    } catch (e: BookException) {
        throw e
    } catch (e: Exception) {
        throw BookException(BookError.CORRUPT, e)
    }

    private fun items(opfPath: String, opf: Element): Map<String, Item> = opf.all("item").associate {
        val path = Paths.resolve(opfPath, it.getAttribute("href"))
        it.getAttribute("id") to Item(path, it.getAttribute("media-type"), it.getAttribute("properties"))
    }

    private fun cover(files: BookFiles, opf: Element, items: Map<String, Item>): String? {
        val coverId = opf.all("meta").firstOrNull { it.getAttribute("name") == "cover" }?.getAttribute("content")
        val cover = items.values.firstOrNull { "cover-image" in it.properties } ?: items[coverId]
        return cover?.path?.takeIf(files::exists)
    }

    private fun packagePath(files: BookFiles): String {
        if (!files.exists("META-INF/container.xml")) return "content.opf"
        return Paths.decode(files.xml("META-INF/container.xml").all("rootfile").first().getAttribute("full-path"))
    }

    private fun Element.authors(): String? = all("creator").mapNotNull { it.cleanText() }.joinToString(", ").ifEmpty { null }

    private class Item(val path: String, val type: String, val properties: String)

    private fun parsePackage(files: BookFiles): TextBook {
        checkDrm(files)
        val opfPath = packagePath(files)
        val opf = files.xml(opfPath)
        val items = items(opfPath, opf)
        val chapters = opf.all("itemref").mapNotNull { items[it.getAttribute("idref")] }
            .filter { files.exists(it.path) }
            .distinctBy { it.path }
            .map { Chapter(it.path, files.size(it.path)) }
        if (chapters.isEmpty()) throw BookException(BookError.EMPTY)

        return TextBook(
            files = files,
            title = opf.text("title"),
            author = opf.authors(),
            language = opf.text("language"),
            coverPath = cover(files, opf, items),
            chapters = chapters,
            // A broken table of contents must not make the whole book unreadable.
            toc = runCatching { parseToc(files, opf, items, chapters) }.getOrDefault(emptyList()),
            about = runCatching { about(opf) }.getOrDefault(BookAbout()),
        )
    }

    /** Without the language, which the text itself knows better. */
    private fun about(opf: Element): BookAbout {
        val metadata = opf.all("metadata").firstOrNull() ?: opf
        val metas = metadata.all("meta")
        fun named(name: String) = metas.firstOrNull { it.getAttribute("name") == name }?.getAttribute("content")?.trim()?.ifEmpty { null }
        // EPUB 3 names the series in an element of its own, and others tell more about it.
        val collection = metas.firstOrNull { it.getAttribute("property") == "belongs-to-collection" }
        val position = collection?.getAttribute("id")?.ifEmpty { null }?.let { id ->
            metas.firstOrNull { it.getAttribute("property") == "group-position" && it.getAttribute("refines") == "#$id" }
        }
        val dates = metadata.all("date").filter { it.getAttribute("opf:event") != "modification" }
        val date = dates.firstOrNull { it.getAttribute("opf:event") == "publication" } ?: dates.firstOrNull()
        return BookAbout(
            series = named("calibre:series") ?: collection?.cleanText(),
            volume = (if (named("calibre:series") != null) named("calibre:series_index") else position?.cleanText())?.removeSuffix(".0"),
            publisher = metadata.text("publisher"),
            year = BookAbout.year(date?.cleanText()),
            subjects = metadata.all("subject").mapNotNull { it.cleanText() }.distinct(),
            description = BookAbout.plain(metadata.all("description").firstOrNull()?.textContent),
        )
    }

    /** Font obfuscation also uses encryption.xml, so only encrypted chapters count as DRM. */
    private fun checkDrm(files: BookFiles) {
        if (files.exists("META-INF/rights.xml") || files.exists("META-INF/license.lcpl")) {
            throw BookException(BookError.DRM)
        }
        if (!files.exists("META-INF/encryption.xml")) return
        val encrypted = files.xml("META-INF/encryption.xml").all("CipherReference").map { it.getAttribute("URI") }
        if (encrypted.any { it.substringAfterLast('.').lowercase() in setOf("html", "xhtml", "htm") }) {
            throw BookException(BookError.DRM)
        }
    }

    private fun parseToc(
        files: BookFiles,
        opf: Element,
        items: Map<String, Item>,
        chapters: List<Chapter>,
    ): List<TocEntry> {
        val index = chapters.withIndex().associate { (i, c) -> c.path to i }
        val out = ArrayList<TocEntry>()

        fun add(base: String, title: String?, href: String, depth: Int) {
            val chapter = index[Paths.resolve(base, href)] ?: return
            if (!title.isNullOrEmpty()) out += TocEntry(title, chapter, Paths.decode(href.substringAfter('#', "")), depth)
        }

        fun nav(base: String, list: Element, depth: Int) {
            for (li in list.children("li")) {
                li.children("a").firstOrNull()?.let { add(base, it.cleanText(), it.getAttribute("href"), depth) }
                li.children("ol").forEach { nav(base, it, depth + 1) }
            }
        }

        fun ncx(base: String, parent: Element, depth: Int) {
            for (point in parent.children("navPoint")) {
                val label = point.children("navLabel").firstOrNull()?.cleanText()
                val src = point.children("content").firstOrNull()?.getAttribute("src")
                if (src != null) add(base, label, src, depth)
                ncx(base, point, depth + 1)
            }
        }

        items.values.firstOrNull { "nav" in it.properties.split(' ') }?.path?.let { path ->
            runCatching {
                val navs = files.xml(path).all("nav")
                val toc = navs.firstOrNull { "toc" in it.getAttribute("epub:type") } ?: navs.firstOrNull()
                toc?.children("ol")?.forEach { nav(path, it, 0) }
            }
        }
        if (out.isEmpty()) {
            val item = items[opf.all("spine").firstOrNull()?.getAttribute("toc")]
                ?: items.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
            item?.path?.let { path -> files.xml(path).all("navMap").firstOrNull()?.let { ncx(path, it, 0) } }
        }
        return out
    }

    private fun BookFiles.xml(path: String): Element {
        val stream = open(path) ?: throw BookException(BookError.CORRUPT)
        return stream.use(::parseXml)
    }

    private fun parseXml(stream: InputStream): Element {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        // Never fetch external DTDs.
        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        builder.setErrorHandler(null)
        return builder.parse(stream).documentElement
    }

    private val spaces = Regex("\\s+")

    private val Node.local: String get() = nodeName.substringAfter(':')

    private fun Element.all(name: String): List<Element> {
        val nodes = getElementsByTagName("*")
        val out = ArrayList<Element>()
        for (i in 0 until nodes.length) (nodes.item(i) as Element).let { if (it.local == name) out += it }
        return out
    }

    private fun Element.children(name: String): List<Element> {
        val out = ArrayList<Element>()
        var node = firstChild
        while (node != null) {
            if (node is Element && node.local == name) out += node
            node = node.nextSibling
        }
        return out
    }

    private fun Element.text(name: String): String? = all(name).firstNotNullOfOrNull { it.cleanText() }

    private fun Element.cleanText(): String? =
        textContent.orEmpty().replace(spaces, " ").trim().ifEmpty { null }
}
