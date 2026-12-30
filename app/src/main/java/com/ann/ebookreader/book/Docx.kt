package com.ann.ebookreader.book

import com.ann.ebookreader.book.BookWriter.Companion.escape
import org.xml.sax.Attributes
import java.io.File
import java.util.Locale

/** Word documents: a ZIP file with the text in one XML file, and styles, lists, notes and pictures in others. */
internal object Docx {

    private const val MAIN = "word/document.xml"

    fun isDocx(files: BookFiles) = files.exists("[Content_Types].xml") && files.names.any { it.startsWith("word/") && it.endsWith(".xml") }

    fun convert(file: File, dir: File) = BookWriter.write(dir) { writer ->
        ZipBookFiles(file).use { files ->
            val main = main(files)
            val links = Links.of(files, main)
            val styles = Styles().also { read(files, links.part("styles"), it) }
            val lists = Lists().also { read(files, links.part("numbering"), it) }
            val notes = Notes()
            val headings = HeadingCount(styles).also { read(files, main, it) }
            if (!files.exists(main)) throw BookException(BookError.CORRUPT)
            read(files, main, Text(writer, styles, lists, notes, links, guesses = headings.count < 2))
            for (kind in listOf("footnotes", "endnotes")) {
                val part = links.part(kind) ?: continue
                if (notes.numbers.keys.none { it.startsWith(kind) }) continue
                read(files, part, Text(writer, styles, lists, notes, Links.of(files, part), guesses = false, noteKind = kind))
            }
            for ((picture, name) in notes.pictures) files.open(picture)?.use { input -> File(dir, name).outputStream().use(input::copyTo) }
            val (title, author) = describe(files)
            writer.finish(BookWriter.Info(title, listOfNotNull(author)))
        }
    }

    fun describe(file: File): Pair<String?, String?> = ZipBookFiles(file).use(::describe)

    /**
     * Word fills in the name of the user of the computer as the author, whatever the text is. It is
     * believed only when somebody gave the document a title too.
     */
    private fun describe(files: BookFiles): Pair<String?, String?> {
        val core = Core()
        runCatching { read(files, "docProps/core.xml", core) }
        val title = core.found["title"]?.takeUnless { it.startsWith("Microsoft Word") } ?: return null to null
        return title to core.found["creator"]
    }

    private fun main(files: BookFiles): String =
        runCatching { Links.of(files, "").part("officeDocument") }.getOrNull()?.takeIf(files::exists) ?: MAIN

    private fun read(files: BookFiles, path: String?, events: XmlEvents) {
        if (path != null) files.open(path)?.use { XmlEvents.read(it, events) }
    }

    private fun Attributes.value() = plain("val")
    private fun Attributes.number(name: String = "val") = plain(name)?.toIntOrNull()
    private fun Attributes.isOn() = value() !in setOf("0", "false", "off", "none")

    private class Core : XmlEvents() {
        val found = HashMap<String, String>()
        private val text = StringBuilder()
        override fun start(name: String, attributes: Attributes) = text.setLength(0)
        override fun text(chars: CharArray, from: Int, count: Int) {
            text.append(chars, from, count)
        }
        override fun end(name: String) {
            text.trim().toString().ifEmpty { null }?.let { found[name] = it }
        }
    }

    /** What a part of the document refers to in others. */
    private class Links(private val base: String) : XmlEvents() {
        private val targets = HashMap<String, String>()
        private val parts = HashMap<String, String>()

        /** Path of the file with the [id]. */
        fun target(id: String): String? = targets[id]
        fun part(type: String): String? = parts[type]

        override fun start(name: String, attributes: Attributes) {
            if (name != "Relationship" || attributes.plain("TargetMode") == "External") return
            val path = Paths.resolve(base, attributes.plain("Target") ?: return)
            attributes.plain("Id")?.let { targets[it] = path }
            attributes.plain("Type")?.let { parts.putIfAbsent(it.substringAfterLast('/'), path) }
        }

        companion object {
            fun of(files: BookFiles, path: String): Links {
                val folder = path.substringBeforeLast('/', "")
                val links = Links(path)
                read(files, (if (folder.isEmpty()) "" else "$folder/") + "_rels/" + path.substringAfterLast('/') + ".rels", links)
                return links
            }
        }
    }

    private class Style(var parent: String? = null, var name: String = "", var level: Int? = null, var list: String? = null, var depth: Int? = null, var align: String? = null, var bold: Boolean? = null, var italic: Boolean? = null)

    private class Styles : XmlEvents() {
        private val all = HashMap<String, Style>()
        private var style: Style? = null

        override fun start(name: String, attributes: Attributes) {
            if (name == "style") {
                style = Style().also { new -> attributes.plain("styleId")?.let { all[it] = new } }
                return
            }
            val style = style ?: return
            when (name) {
                "name" -> style.name = attributes.value().orEmpty().lowercase()
                "basedOn" -> style.parent = attributes.value()
                "outlineLvl" -> style.level = attributes.number()
                "numId" -> style.list = attributes.value()
                "ilvl" -> style.depth = attributes.number()
                "jc" -> style.align = attributes.value()
                "b" -> style.bold = attributes.isOn()
                "i" -> style.italic = attributes.isOn()
            }
        }

        override fun end(name: String) {
            if (name == "style") style = null
        }

        /** From the style called [id], or the nearest one it is made from. */
        fun <T : Any> find(id: String?, get: (Style) -> T?): T? {
            var style = all[id]
            // Styles that are made from each other would never end.
            repeat(12) {
                val now = style ?: return null
                get(now)?.let { return it }
                style = all[now.parent]
            }
            return null
        }

        /** 0 for the highest headings. */
        fun level(id: String?): Int? = find(id) { style ->
            style.level ?: style.name.takeIf { it.startsWith("heading ") }?.substringAfter(' ')?.toIntOrNull()?.minus(1)
        }?.takeIf { it in 0..8 }

        fun isTitle(id: String?) = all[id]?.name == "title"
        fun isContents(id: String?) = all[id]?.name?.startsWith("toc ") == true
    }

    /** Numbers and signs in front of paragraphs, which are not part of the text. */
    private class Lists : XmlEvents() {
        private class Level(var start: Int = 1, var format: String = "decimal", var pattern: String = "")

        private val kinds = HashMap<String, HashMap<Int, Level>>()
        private val kindOf = HashMap<String, String>()
        private val restarted = HashMap<String, HashMap<Int, Int>>()
        private val counts = HashMap<String, Array<Int?>>()

        private var kind: HashMap<Int, Level>? = null
        private var list: String? = null
        private var level: Level? = null
        private var changed = 0

        override fun start(name: String, attributes: Attributes) {
            when (name) {
                "abstractNum" -> kind = HashMap<Int, Level>().also { kinds[attributes.plain("abstractNumId").orEmpty()] = it }
                "num" -> {
                    kind = null
                    list = attributes.plain("numId")
                }
                "abstractNumId" -> list?.let { kindOf[it] = attributes.value().orEmpty() }
                "lvlOverride" -> changed = attributes.number("ilvl") ?: 0
                "startOverride" -> list?.let { restarted.getOrPut(it) { HashMap() }[changed] = attributes.number() ?: 1 }
                "lvl" -> level = Level().also { kind?.put(attributes.number("ilvl") ?: 0, it) }
                "start" -> level?.start = attributes.number() ?: 1
                "numFmt" -> level?.format = attributes.value().orEmpty()
                "lvlText" -> level?.pattern = attributes.value().orEmpty()
            }
        }

        /** Counts one on and returns what stands in front of the paragraph. Null when it is not in a list. */
        fun next(list: String, depth: Int): String? {
            val kindName = kindOf[list] ?: return null
            val levels = kinds[kindName] ?: return null
            val level = levels[depth] ?: return null
            val own = restarted[list]
            fun first(at: Int) = own?.get(at) ?: levels[at]?.start ?: 1
            // Lists of one kind go on counting, unless one begins anew.
            val count = counts.getOrPut(if (own == null) "kind $kindName" else "list $list") { arrayOfNulls(LEVELS) }
            if (depth !in 0 until LEVELS) return null
            count[depth] = count[depth]?.plus(1) ?: first(depth)
            for (i in depth + 1 until LEVELS) count[i] = null
            return when (level.format) {
                "none" -> null
                "bullet" -> "•"
                else -> PLACE.replace(level.pattern) { m ->
                    val at = m.groupValues[1].toInt() - 1
                    format(count.getOrNull(at) ?: first(at), levels[at]?.format)
                }.trim().ifEmpty { null }
            }
        }

        private fun format(n: Int, format: String?): String = when (format) {
            "lowerLetter" -> letters(n)
            "upperLetter" -> letters(n).uppercase(Locale.ROOT)
            "lowerRoman" -> roman(n)
            "upperRoman" -> roman(n).uppercase(Locale.ROOT)
            "decimalZero" -> "%02d".format(Locale.ROOT, n)
            else -> "$n"
        }

        /** After z comes aa, then bb. */
        private fun letters(n: Int) = if (n !in 1..260) "$n" else ('a' + (n - 1) % 26).toString().repeat((n - 1) / 26 + 1)

        private fun roman(n: Int): String {
            if (n !in 1..3999) return "$n"
            var rest = n
            return buildString {
                for ((value, sign) in ROMAN) {
                    while (rest >= value) {
                        append(sign)
                        rest -= value
                    }
                }
            }
        }

        private companion object {
            const val LEVELS = 9
            val PLACE = Regex("%([1-9])")
            val ROMAN = listOf(1000 to "m", 900 to "cm", 500 to "d", 400 to "cd", 100 to "c", 90 to "xc", 50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i")
        }
    }

    /** Finds out whether the document marks its headings. Many are only written in bold letters. */
    private class HeadingCount(private val styles: Styles) : XmlEvents() {
        var count = 0
        override fun start(name: String, attributes: Attributes) {
            val isHeading = name == "pStyle" && styles.level(attributes.value()) != null || name == "outlineLvl" && attributes.number() in 0..8
            if (isHeading && ++count > 1) stop()
        }
    }

    /** What the text referred to, in the order it did. */
    private class Notes {
        val numbers = LinkedHashMap<String, Int>()
        val pictures = LinkedHashMap<String, String>()
        var isBegun = false
    }

    /** A paragraph of the text, with what its own properties say. */
    private class Line {
        var style: String? = null
        var level: Int? = null
        var list: String? = null
        var depth: Int? = null
        var align: String? = null
        val html = StringBuilder()
        val plain = StringBuilder()
        var hasPicture = false

        /** Goes on with a paragraph that was too long for one. */
        var isRest = false
    }

    private class Text(
        private val writer: BookWriter,
        private val styles: Styles,
        private val lists: Lists,
        private val notes: Notes,
        private val links: Links,
        private val guesses: Boolean,
        /** Set for the file with the notes, of which only those are read that the text refers to. */
        private val noteKind: String? = null,
    ) : XmlEvents() {

        private var line: Line? = null
        private var inLineProperties = false
        private var inRunProperties = false
        private var inText = false
        private var skipped = 0

        /** Tags for the look of the letters: those wanted now and those open in the paragraph. */
        private val wanted = LinkedHashSet<String>()
        private var opened = emptyList<String>()
        private var isHidden = false
        private var inLink = false

        private class Cell(var span: Int = 1, var isMerged: Boolean = false, var isOpen: Boolean = false)

        private val cells = ArrayList<Cell>()

        /** Number of the note being read, until it is written. */
        private var note: Int? = null

        override fun start(name: String, attributes: Attributes) {
            if (skipped > 0 || name in SKIPPED) {
                skipped++
                return
            }
            if (inLineProperties) return lineProperty(name, attributes)
            if (inRunProperties) return runProperty(name, attributes)
            when (name) {
                "footnote", "endnote" -> startNote(attributes.plain("id").orEmpty())
                "tbl" -> {
                    openCell()
                    writer.begin("<table>")
                }
                "tr" -> writer.begin("<tr>")
                "tc" -> cells += Cell()
                "gridSpan" -> cells.lastOrNull()?.span = attributes.number() ?: 1
                // Only the first of the cells that are joined has text.
                "vMerge" -> cells.lastOrNull()?.isMerged = attributes.value() != "restart"
                "bookmarkStart" -> attributes.plain("name")?.takeIf { it != "_GoBack" }?.let { writer.anchor("mark $it") }
                "p" -> {
                    openCell()
                    line = Line()
                }
                "pPr" -> inLineProperties = true
                "r" -> {
                    wanted.clear()
                    isHidden = false
                }
                "rPr" -> inRunProperties = true
                "hyperlink" -> attributes.plain("anchor")?.let { startLink(writer.linkTo("mark $it")) }
                else -> line?.let { inRun(it, name, attributes) }
            }
        }

        private fun lineProperty(name: String, attributes: Attributes) {
            val line = line ?: return
            when (name) {
                "pStyle" -> line.style = attributes.value()
                "outlineLvl" -> line.level = attributes.number()
                "numId" -> line.list = attributes.value()
                "ilvl" -> line.depth = attributes.number()
                "jc" -> line.align = attributes.value()
            }
        }

        private fun runProperty(name: String, attributes: Attributes) {
            fun set(tag: String, isOn: Boolean = attributes.isOn()) = if (isOn) wanted += tag else wanted -= tag
            when (name) {
                "rStyle" -> {
                    set("b", styles.find(attributes.value(), Style::bold) == true)
                    set("i", styles.find(attributes.value(), Style::italic) == true)
                }
                "b", "i", "u" -> set(name)
                "strike", "dstrike" -> set("s")
                "vertAlign" -> when (attributes.value()) {
                    "superscript" -> set("sup", true)
                    "subscript" -> set("sub", true)
                }
                "vanish" -> isHidden = attributes.isOn()
            }
        }

        private fun inRun(line: Line, name: String, attributes: Attributes) {
            when (name) {
                "t" -> inText = true
                "tab" -> add(line, " ")
                "noBreakHyphen" -> add(line, "\u2011")
                "cr" -> lineBreak(line)
                "br" -> if (attributes.plain("type").let { it == null || it == "textWrapping" }) lineBreak(line)
                "footnoteReference", "endnoteReference" -> reference(line, name.removeSuffix("Reference") + "s", attributes.plain("id").orEmpty())
                "footnoteRef", "endnoteRef" -> note?.let { n ->
                    look(line, emptySet())
                    line.html.append(writer.linkTo("reference $n")).append(n).append("</a>.")
                    note = null
                }
                "blip" -> attributes.plain("embed")?.let { picture(line, it) }
                "imagedata" -> attributes.plain("id")?.let { picture(line, it) }
            }
        }

        private fun lineBreak(line: Line) {
            // Text copied from a web page may be one paragraph as a whole.
            if (line.html.length > LONG && !inLink) {
                look(line, emptySet())
                write(line)
                this.line = Line().apply {
                    style = line.style
                    align = line.align
                    isRest = true
                }
                return
            }
            line.html.append("<br/>")
            line.plain.append(' ')
        }

        private fun add(line: Line, text: String) {
            if (isHidden) return
            look(line, wanted)
            line.html.append(escape(text))
            line.plain.append(text)
        }

        /** Word begins a new run at every correction, so tags are kept open while the letters look the same. */
        private fun look(line: Line, tags: Set<String>) {
            if (tags.size == opened.size && opened.containsAll(tags)) return
            opened.asReversed().forEach { line.html.append("</$it>") }
            opened = tags.toList()
            opened.forEach { line.html.append("<$it>") }
        }

        private fun reference(line: Line, kind: String, id: String) {
            if (noteKind != null) return
            val key = "$kind $id"
            val isFirst = key !in notes.numbers
            val n = notes.numbers.getOrPut(key) { notes.numbers.size + 1 }
            if (isFirst) writer.anchor("reference $n")
            look(line, emptySet())
            line.html.append("<sup>").append(writer.linkTo("note $n")).append(n).append("</a></sup>")
        }

        private fun picture(line: Line, id: String) {
            val path = links.target(id) ?: return
            // Drawings of Windows itself cannot be shown.
            if (path.substringAfterLast('.').lowercase() !in BookWriter.PICTURES) return
            val name = notes.pictures.getOrPut(path) { writer.picture(path) }
            line.html.append("<img src=\"").append(name).append("\"/>")
            line.hasPicture = true
        }

        private fun startLink(tag: String) {
            val line = line ?: return
            look(line, emptySet())
            line.html.append(tag)
            inLink = true
        }

        private fun startNote(id: String) {
            val n = notes.numbers["$noteKind $id"]
            if (n == null) {
                skipped = 1
                return
            }
            if (!notes.isBegun) writer.heading(NOTES, NOTES, 0)
            notes.isBegun = true
            note = n
            writer.anchor("note $n")
        }

        private fun openCell() {
            val cell = cells.lastOrNull() ?: return
            if (cell.isOpen) return
            cell.isOpen = true
            writer.begin(if (cell.span in 2..100) "<td colspan=\"${cell.span}\">" else "<td>")
        }

        override fun text(chars: CharArray, from: Int, count: Int) {
            if (inText && skipped == 0) line?.let { add(it, String(chars, from, count)) }
        }

        override fun end(name: String) {
            if (skipped > 0) {
                skipped--
                return
            }
            when (name) {
                "pPr" -> inLineProperties = false
                "rPr" -> if (!inLineProperties) inRunProperties = false
                "t" -> inText = false
                "hyperlink" -> if (inLink) {
                    line?.let {
                        look(it, emptySet())
                        it.html.append("</a>")
                    }
                    inLink = false
                }
                "p" -> {
                    line?.let {
                        look(it, emptySet())
                        write(it)
                    }
                    line = null
                }
                "tc" -> {
                    openCell()
                    cells.removeAt(cells.size - 1)
                    writer.end("</td>")
                }
                "tr" -> writer.end("</tr>")
                "tbl" -> writer.end("</table>")
            }
        }

        private fun write(line: Line) {
            val text = line.plain.toString().replace(SPACES, " ").trim()
            if (text.isEmpty() && !line.hasPicture || cells.lastOrNull()?.isMerged == true) return
            val list = if (line.isRest) null else (line.list ?: styles.find(line.style, Style::list))?.takeIf { it != "0" }
            val label = list?.let { lists.next(it, line.depth ?: styles.find(line.style, Style::depth) ?: 0) }
            val html = (if (label == null) "" else "$label ").let(::escape) + line.html.toString().trim()
            val title = listOfNotNull(label, text).joinToString(" ")
            val level = (line.level ?: styles.level(line.style))?.takeIf { it in 0..8 }
            val canBeHeading = !line.isRest && cells.isEmpty() && noteKind == null && text.isNotEmpty()
            val guess = if (canBeHeading && guesses && level == null && label == null && !styles.isContents(line.style)) ChapterLines.rank(text) else null
            when {
                canBeHeading && styles.isTitle(line.style) -> writer.heading(html, title, 0, inToc = false)
                canBeHeading && level != null -> writer.heading(html, title, level, startsPage = level == 0 || ChapterLines.rank(text) != null)
                guess != null -> writer.heading(html, title, guess, isGuess = true)
                label != null -> writer.item(html, line.depth ?: 0)
                else -> writer.paragraph(html, ALIGN[line.align ?: styles.find(line.style, Style::align)] ?: if (text.isEmpty()) "c" else null)
            }
        }
    }

    /** Text that was deleted, other ways to show the same, and what cannot be shown. */
    private val SKIPPED = setOf("del", "moveFrom", "Fallback", "txbxContent", "oMath", "oMathPara", "sectPr", "pPrChange", "rPrChange", "tblPr", "tblGrid", "trPr")
    private val ALIGN = mapOf("center" to "c", "right" to "r", "end" to "r")
    private val SPACES = Regex("\\s+")

    private const val LONG = 8000

    /** The heading of the notes, which have none of their own. */
    const val NOTES = "Chú thích"
}
