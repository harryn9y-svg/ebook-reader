package com.ann.ebookreader.book

import java.io.File
import java.util.regex.Pattern

/**
 * Old Kindle books (MOBI, PRC) are one huge HTML file. Splits it into chapter files and points the
 * OPF and NCX at them, so the reader only ever loads a few chapters into memory.
 */
object MobiSplitter {

    private const val PART = "part00000.html"
    private const val MIN_SIZE = 64 * 1024
    private const val MAX_CHUNK = 160 * 1024
    private const val MANY_CHUNKS = 1500
    private const val MERGED_CHUNK = 32 * 1024
    private const val SPACE = "&nbsp;"

    // Java's own patterns where a text is gone through: a Regex copies it on Android for every single match.
    private val pageBreak = Pattern.compile("</?mbp:pagebreak[^>]*>", Pattern.CASE_INSENSITIVE)
    private val bodyOpen = Regex("<body[^>]*>", RegexOption.IGNORE_CASE)
    private val bodyClose = Pattern.compile("</body\\s*>", Pattern.CASE_INSENSITIVE)
    private val blocks = listOf("h1", "h2", "h3", "h4", "h5", "h6", "p", "div")
    private val media = listOf("img", "image", "svg", "video", "audio", "hr")
    private val idAttr = Pattern.compile("\\s(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
    private val localLink = Pattern.compile("(href\\s*=\\s*[\"'])(?:part00000\\.html)?#([^\"']+)", Pattern.CASE_INSENSITIVE)
    private val ncxLink = Regex("(src\\s*=\\s*\")part00000\\.html(?:#([^\"]*))?\"")

    fun split(dir: File) {
        val part = File(dir, PART)
        val opf = File(dir, "content.opf")
        if (!part.isFile || !opf.isFile || File(dir, "part00001.html").exists()) return
        val html = part.readText()
        if (html.length < MIN_SIZE && !pageBreak.matcher(html).find()) return

        val open = bodyOpen.find(html)
        val start = open?.range?.last?.plus(1) ?: 0
        val end = lastBodyClose(html, start) ?: html.length
        val chunks = chunks(html, start, end)
        if (chunks.size < 2) return

        val chapterOf = HashMap<String, Int>()
        chunks.forEachIndexed { i, r ->
            val ids = idAttr.matcher(html.substring(r.first, r.last + 1))
            while (ids.find()) ids.group(1)?.let { chapterOf.putIfAbsent(it, i) }
        }

        // Keep <head>: styles may live there. Drop the Mobipocket <guide>, which is not HTML.
        val style = Regex("<style.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html.substring(0, start)).joinToString("") { it.value }
        chunks.forEachIndexed { i, r ->
            val part = html.substring(r.first, r.last + 1)
            val body = StringBuilder(part.length + 1024)
            val links = localLink.matcher(part)
            var done = 0
            while (links.find()) {
                val target = chapterOf[links.group(2)] ?: continue
                body.append(part, done, links.start()).append(links.group(1)).append(name(target)).append('#').append(links.group(2))
                done = links.end()
            }
            body.append(part, done, part.length)
            File(dir, name(i)).writer().use { it.append("<html><head>").append(style).append("</head><body>").append(body).append("</body></html>") }
        }

        val manifest = chunks.indices.joinToString("") {
            "<item id=\"split$it\" href=\"${name(it)}\" media-type=\"application/xhtml+xml\"/>"
        }
        val spine = chunks.indices.joinToString("") { "<itemref idref=\"split$it\"/>" }
        opf.writeText(
            opf.readText()
                .replace(Regex("<itemref idref=\"part00000\"\\s*/>")) { spine }
                .replace(Regex("<item id=\"part00000\"[^>]*/>")) { manifest },
        )
        dir.listFiles { f -> f.extension == "ncx" }?.forEach { ncx ->
            ncx.writeText(
                ncxLink.replace(ncx.readText()) { m ->
                    val id = m.groupValues[2]
                    val file = name(chapterOf[id] ?: 0)
                    "${m.groupValues[1]}$file${if (id.isEmpty()) "" else "#$id"}\""
                },
            )
        }
        part.delete()
    }

    private fun name(i: Int) = "split%05d.html".format(java.util.Locale.ROOT, i)

    private fun chunks(html: String, start: Int, end: Int): List<IntRange> {
        val out = ArrayList<IntRange>()
        var from = start
        // Ids that sit in chunks without content must survive, so empty chunks join the next one.
        fun emit(to: Int) {
            var pos = from
            while (to - pos > MAX_CHUNK) {
                val cut = blockAfter(html, pos + MAX_CHUNK * 3 / 4) ?: break
                if (cut >= to) break
                out += pos until cut
                pos = cut
            }
            if (pos < to) out += pos until to
        }
        val breaks = pageBreak.matcher(html)
        while (breaks.find()) {
            if (breaks.start() < start) continue
            if (breaks.start() >= end) break
            if (hasContent(html, from, breaks.start())) {
                emit(breaks.start())
                from = breaks.end()
            }
        }
        if (hasContent(html, from, end) || out.isEmpty()) emit(end)
        return if (out.size > MANY_CHUNKS) merged(out) else out
    }

    /** Dictionaries break the page after every entry; thousands of tiny chapters would be slow. */
    private fun merged(chunks: List<IntRange>): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (c in chunks) {
            val last = out.lastOrNull()
            if (last != null && c.last - last.first < MERGED_CHUNK) out[out.size - 1] = last.first..c.last else out += c
        }
        return out
    }

    /** A picture, or a letter outside of the tags. Ends at the first of them, as this may be the whole book. */
    internal fun hasContent(html: String, from: Int, to: Int): Boolean {
        var i = from
        while (i < to) {
            val c = html[i]
            when {
                c == '<' -> {
                    if (media.any { isTag(html, i, it) { next -> !next.isLetterOrDigit() && next != '_' } }) return true
                    val close = html.indexOf('>', i)
                    if (close !in i until to) return true
                    i = close + 1
                }
                c.isWhitespace() -> i++
                html.startsWith(SPACE, i) && i + SPACE.length <= to -> i += SPACE.length
                else -> return true
            }
        }
        return false
    }

    private fun blockAfter(html: String, from: Int): Int? {
        var i = html.indexOf('<', from)
        while (i >= 0) {
            if (blocks.any { isTag(html, i, it) { next -> next == '>' || next.isWhitespace() } }) return i
            i = html.indexOf('<', i + 1)
        }
        return null
    }

    /** The tag called [name] begins at [at], with a letter after it that [ends] the name. */
    private inline fun isTag(html: String, at: Int, name: String, ends: (Char) -> Boolean): Boolean {
        val after = at + 1 + name.length
        return html.regionMatches(at + 1, name, 0, name.length, ignoreCase = true) && after < html.length && ends(html[after])
    }

    private fun lastBodyClose(html: String, start: Int): Int? {
        val closes = bodyClose.matcher(html)
        var last: Int? = null
        while (closes.find()) if (closes.start() >= start) last = closes.start()
        return last
    }
}
