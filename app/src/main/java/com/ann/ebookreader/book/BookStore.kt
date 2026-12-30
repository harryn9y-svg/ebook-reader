package com.ann.ebookreader.book

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Properties

data class StoredBook(
    val id: String,
    val title: String,
    val author: String?,
    val format: BookFormat,
    val dir: File,
    /** True for books shown as a list of pictures: PDF, comics, and manga in a text format. */
    val hasPages: Boolean,
    /** Where the book lies on the phone, when it was found by a scan and not copied into the app. */
    val file: File? = null,
    /** Belongs with the comics of the library. A guess for Kindle books that were never opened. */
    val isComic: Boolean = false,
    val addedAt: Long = 0,
    /** Path inside the archive at [file], for a book that lies in one. It is taken out when it is opened. */
    val entry: String? = null,
    /** Tells its file apart from others, when that is not the [id]: the file was replaced by another version of the book. */
    val print: String? = null,
) {
    /** [title] and [author] as [BookSearch] compares them. Kept: for a whole library that takes long, and it is needed for every letter typed. */
    val plainTitle: String by lazy(LazyThreadSafetyMode.PUBLICATION) { BookSearch.plain(title) }
    val plainAuthor: String by lazy(LazyThreadSafetyMode.PUBLICATION) { BookSearch.plain(author.orEmpty()) }

    val source: File get() = if (file == null || entry != null) File(dir, BookStore.SOURCE) else file
    val content: File get() = File(dir, BookImporter.CONTENT)

    /** False when the file of the book has to be unpacked first. */
    val isReady: Boolean get() = when {
        format.isUnpacked -> content.isDirectory
        entry != null -> source.isFile
        else -> true
    }

    /** What holds the book on the phone: a folder, or an archive with books inside. */
    val holder: File? get() = if (entry != null) file else file?.parentFile

    /** As people know it, such as "EPUB" or "AZW3". */
    val formatName: String get() = when (format) {
        BookFormat.KINDLE -> (entry ?: file?.name)?.substringAfterLast('.')?.uppercase()?.takeIf { it in KINDLE_NAMES } ?: "Kindle"
        BookFormat.ZIP_COMIC -> "CBZ"
        BookFormat.RAR_COMIC -> "CBR"
        BookFormat.SEVEN_COMIC -> "CB7"
        BookFormat.EPUB, BookFormat.PDF, BookFormat.FB2, BookFormat.DOCX, BookFormat.TXT -> format.name
    }

    fun openFiles(): BookFiles = if (content.isDirectory) DirBookFiles(content) else ZipBookFiles(source)

    /** Paths of the pages of a comic, in reading order. */
    fun pageNames(files: BookFiles): List<String> {
        val list = File(dir, BookStore.PAGES)
        return when {
            list.isFile -> list.readLines()
            // Unpacked archives hold only pages, already named in reading order.
            files is DirBookFiles -> files.names
            else -> BookImporter.comicPages(files)
        }
    }

    private companion object {
        val KINDLE_NAMES = setOf("AZW3", "AZW", "MOBI", "PRC")
    }
}

/**
 * The library: one directory in the app's private storage for each book. Blocking: call from a background thread.
 * Only one for each [root], as it relies on knowing of every change.
 */
class BookStore(private val root: File) {

    /** Books by the name of their directory, so that a large library is not read from its files again and again. */
    private val known = HashMap<String, StoredBook>()

    /** All of them in one file beside [root], which is read much faster than that of each book. There only while it is right. */
    private val index = BookIndex(File(root.path + ".index"), root)
    private var isIndexed = false
    private var isIndexRead = false

    /** Beside [root] too. */
    private val removed = RemovedBooks(File(root.path + ".removed"))

    /** Names of the directories for passing use that were made since the app started. */
    private val passing = HashSet<String>()

    fun list(): List<StoredBook> {
        synchronized(known) {
            if (!isIndexRead) {
                isIndexRead = true
                index.read()?.let {
                    known += it.associateBy(StoredBook::id)
                    isIndexed = true
                }
            }
        }
        val names = root.list { _, name -> !name.startsWith(".") }.orEmpty()
        val books = names.mapNotNull { name ->
            synchronized(known) {
                known[name] ?: runCatching { readMeta(File(root, name)) }.getOrNull()?.also {
                    known[name] = it
                    isIndexed = false
                }
            }
        }
        synchronized(known) { if (!isIndexed) isIndexed = index.write(known.values) }
        return books.sortedWith(compareBy(NaturalOrder) { it.title })
    }

    /** Before anything about the book called [name] changes, so that the index is never wrong, whenever the app ends. */
    private fun forgetKnown(name: String) {
        known.remove(name)
        index.delete()
        isIndexed = false
    }

    fun add(name: String, open: () -> InputStream?): StoredBook {
        val temp = passingDir(IMPORT)
        try {
            val source = File(temp, SOURCE)
            val id = copy(open, source)
            val target = File(root, id)
            // The same content was added before.
            runCatching { readMeta(target) }.getOrNull()?.let { return it }

            val outer = BookFormat.detect(source, name)
            if (outer.isArchive && Archives.books(Archives.names(source, outer)).isNotEmpty()) return addInside(source, outer, temp)
            val format = BookImporter.prepare(source, temp, outer)
            var title = name.substringBeforeLast('.').ifBlank { name }
            var author: String? = null
            if (format.isText) {
                val files = if (format.isUnpacked) DirBookFiles(File(temp, BookImporter.CONTENT)) else ZipBookFiles(source)
                files.use {
                    val book = TextBookParser.parse(it)
                    title = book.title ?: title
                    author = book.author
                }
            }
            // The file may be found by a scan later on. What is left of an unpacked one does not tell any more that it is the same.
            val copyOf = if (format.isUnpacked) fingerprint(source) else null
            // A book never takes its space twice.
            val isComic = format == BookFormat.KINDLE && runCatching { MobiHeader.read(source).isComic }.getOrDefault(false)
            if (format.isUnpacked) source.delete()
            // Written last: a directory without it is an unfinished import and is ignored.
            saveMeta(temp, title, author, format, isComic = isComic, copyOf = copyOf)
            target.deleteRecursively()
            if (!temp.renameTo(target)) throw BookException(BookError.IO)
            return readMeta(target)
        } catch (e: IOException) {
            throw BookException(BookError.IO, e)
        } catch (e: SecurityException) {
            throw BookException(BookError.IO, e)
        } finally {
            temp.deleteRecursively()
        }
    }

    /** Adds every book that can be read in the archive at [source]. Returns the first. */
    private fun addInside(source: File, format: BookFormat, temp: File): StoredBook {
        val dir = File(temp, "inside").apply { mkdirs() }
        val names = Archives.books(Archives.names(source, format))
        val files = Archives.extract(source, format, dir) { it in names }
        val added = names.mapNotNull { name -> files[name]?.let { file -> runCatching { add(name.substringAfterLast('/')) { file.inputStream() } } } }
        return added.firstNotNullOfOrNull { it.getOrNull() } ?: throw added.firstOrNull()?.exceptionOrNull() ?: BookException(BookError.EMPTY)
    }

    /**
     * Adds the book lying at [file], or those in the archive there, without copying it. Returns how many are new:
     * the library may have them already, possibly as one of [copies]. [before] are those that were found at [file] earlier.
     * Books the reader removed by hand stay away, unless they are wanted again [withRemoved].
     */
    fun link(file: File, copies: List<StoredBook> = emptyList(), before: List<StoredBook> = booksAt(file), withRemoved: Boolean = false): Int {
        val print = fingerprint(file)
        if (withRemoved) return placeAll(file, print, copies, before).added
        val abouts = if (print in removed) emptyList() else describe(file) { entry -> idOf(print, entry) !in removed }
        return place(file, print, copies, before, abouts).added
    }

    private fun booksAt(file: File) = list().filter { it.file == file }

    private class Placed(val ids: List<String>, val added: Int)

    private fun place(file: File, print: String, copies: List<StoredBook>, before: List<StoredBook>, abouts: List<About>): Placed {
        val ids = ArrayList<String>()
        var added = 0
        for (about in abouts) {
            if (copies.any { it.isCopyOf(about) }) continue
            // Another version of the book, saved in place of the old one, goes on as the same book.
            val replaced = if (about.entry == null) replacedBy(about, print, before) else null
            val id = if (about.entry == null) knownBy(print) ?: replaced?.id ?: print else idOf(print, about.entry)
            val target = File(root, id)
            ids += target.name
            if (runCatching { readMeta(target) }.getOrNull()?.file?.let { it != file && Phone.find(it) != null } == true) continue
            if (!target.exists()) added++
            target.mkdirs()
            // Pages, covers and the like were made from the old version.
            if (id == replaced?.id) target.listFiles { made -> made.name != META }?.forEach(File::deleteRecursively)
            saveMeta(target, about.title, about.author, about.format, file, about.isComic, about.entry, print.takeIf { about.entry == null && it != id })
        }
        // Something else lies there now: what was there before is gone. The same file may be known as a copy, too.
        before.filter { it.id !in ids && (it.print ?: it.id) != print }.forEach(::remove)
        return Placed(ids, added)
    }

    /** Those that were removed by hand count as any other book again. */
    private fun placeAll(file: File, print: String, copies: List<StoredBook>, before: List<StoredBook>, abouts: List<About> = describe(file)): Placed =
        place(file, print, copies, before, abouts).also { removed.books = removed.books - it.ids.toSet() - print }

    /** True when books of the archive at [file] were removed by hand. */
    fun lacksBooks(file: File): Boolean =
        removed.books.values.any(String::isNotEmpty) && runCatching { fingerprint(file) in removed.books.values }.getOrDefault(false)

    /** The id of the book whose file has this [print]. */
    private fun knownBy(print: String): String? =
        if (File(root, print).exists()) print else synchronized(known) { known.values.firstOrNull { it.print == print }?.id }

    private fun replacedBy(about: About, print: String, before: List<StoredBook>): StoredBook? =
        before.singleOrNull()?.takeIf { it.entry == null && (it.print ?: it.id) != print && it.format == about.format && it.title == about.title }

    private fun idOf(archive: String, entry: String) =
        MessageDigest.getInstance("SHA-256").digest("$archive/$entry".toByteArray()).toId()

    private fun ByteArray.toId() = take(12).joinToString("") { "%02x".format(it) }

    /** [size] is null when the book was not looked at, but only its name in an archive. */
    private class About(
        val format: BookFormat,
        val title: String,
        val author: String?,
        val isComic: Boolean,
        val size: Long?,
        val entry: String? = null,
    )

    /** In an archive only the entries that are [wanted] are looked at. */
    private fun describe(file: File, wanted: (String) -> Boolean = { true }): List<About> {
        val format = BookFormat.detect(file)
        // Going through a large RAR takes a while, so one that is named as a comic is believed.
        val isKnown = format != BookFormat.ZIP_COMIC && file.extension.lowercase() in Archives.COMICS
        if (format.isArchive && !isKnown) {
            val names = Archives.names(file, format)
            val books = Archives.books(names)
            if (books.isNotEmpty()) return books.filter(wanted).let { if (it.isEmpty()) emptyList() else describeInside(file, format, it) }
            if (names.none(BookImporter::isPage)) throw BookException(BookError.EMPTY)
        }
        return listOf(describe(file, format, file.nameWithoutExtension))
    }

    private fun describe(file: File, format: BookFormat, name: String, entry: String? = null): About {
        var isComic = false
        val (title, author) = when (format) {
            BookFormat.EPUB -> ZipBookFiles(file).use(TextBookParser::describe)
            BookFormat.KINDLE -> MobiHeader.read(file).let {
                isComic = it.isComic
                it.title to it.author
            }
            BookFormat.FB2 -> Fb2.describe(file)
            BookFormat.DOCX -> Docx.describe(file)
            else -> null to null
        }
        return About(format, title ?: name, author, isComic, sizeOf(file), entry)
    }

    private fun describeInside(file: File, format: BookFormat, books: List<String>): List<About> {
        val dir = passingDir(LOOK)
        try {
            // Only text books tell more than their name does. In a very large archive that is not worth the wait.
            fun isText(name: String) = Archives.formatOf(name)?.isText == true
            val files = if (sizeOf(file) > MAX_LOOK || books.none(::isText)) emptyMap() else {
                Archives.extract(file, format, dir) { it in books && isText(it) }
            }
            val abouts = books.map { entry ->
                runCatching {
                    val name = entry.substringAfterLast('/').substringBeforeLast('.')
                    val inner = files[entry]
                    if (inner != null) describe(inner, BookFormat.detect(inner), name, entry)
                    else About(Archives.formatOf(entry)!!, name, null, isComic = false, size = null, entry)
                }
            }
            return abouts.mapNotNull { it.getOrNull() }.ifEmpty { throw abouts.first().exceptionOrNull()!! }
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun StoredBook.isCopyOf(about: About) =
        about.size != null && format == about.format && title == about.title && (!source.exists() || source.length() == about.size)

    /** The book lying at [file], added to the library when it is not there yet, without copying it. Also one that was removed by hand. */
    fun at(file: File): StoredBook {
        val books = list()
        books.firstOrNull { it.file == file && isUnchanged(it) }?.takeUnless { it.entry != null && lacksBooks(file) }?.let { return it }
        val copies = books.filter { it.file == null }
        val abouts = describe(file)
        placeAll(file, fingerprint(file), copies, books.filter { it.file == file }, abouts).ids.firstNotNullOfOrNull { id -> runCatching { readMeta(File(root, id)) }.getOrNull() }?.let { return it }
        // It was copied into the app before.
        return copies.first { copy -> abouts.any { copy.isCopyOf(it) } }
    }

    /**
     * Adds the book lying at [file] without copying it, after a look inside. One that cannot be read is not added.
     * Returns the first when it is an archive with several.
     */
    fun addAt(file: File): StoredBook {
        val before = list().map { it.id }.toSet()
        val removedBefore = removed.books
        val book = at(file)
        if (book.id in before || list().count { it.file == file } > 1) return book
        var isGood = false
        try {
            return prepare(book).also { isGood = true }
        } finally {
            if (!isGood) {
                remove(book)
                removed.books = removedBefore
            }
        }
    }

    /** [now] is what lies at the place of the book. */
    fun isUnchanged(book: StoredBook, now: PhoneItem? = book.file?.let(Phone::find)): Boolean {
        if (book.file == null) return true
        val meta = properties(book.dir)
        return now != null && meta.getProperty("size") == now.size.toString() && meta.getProperty("modified") == now.modified.toString()
    }

    private fun sizeOf(file: File) = Phone.find(file)?.size ?: 0

    /** Tells files apart by their size and a few pieces, so a book that was moved keeps its reading place. */
    private fun fingerprint(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        Phone.open(file).use { input ->
            val length = input.channel.size()
            digest.update(length.toString().toByteArray())
            for (part in 0..3) {
                digest.update(input.channel.bytes((length - PIECE).coerceAtLeast(0) / 3 * part, minOf(PIECE, length).toInt()))
            }
        }
        return digest.digest().toId()
    }

    /** Makes [book] ready to be read: unpacks it when needed and finds out whether it is a picture book. */
    fun prepare(book: StoredBook): StoredBook {
        if (book.file != null && Phone.find(book.file) == null) throw BookException(if (Phone.isClosed(book.file)) BookError.CLOSED else BookError.MISSING)
        try {
            val ready = if (book.isReady) book else unpack(book)
            if (ready.isRemade) {
                ready.content.setLastModified(System.currentTimeMillis())
                ready.dir.setLastModified(System.currentTimeMillis())
                forgetOldContent()
            }
            return withLayout(ready)
        } catch (e: IOException) {
            throw BookException(BookError.IO, e)
        } catch (e: SecurityException) {
            throw BookException(BookError.IO, e)
        }
    }

    private fun unpack(book: StoredBook): StoredBook {
        val temp = File(book.dir, ".unpack").apply { deleteRecursively(); mkdirs() }
        try {
            if (book.entry == null || book.file == null) {
                BookImporter.prepare(book.source, temp, book.format)
                if (!File(temp, BookImporter.CONTENT).renameTo(book.content)) throw BookException(BookError.IO)
                return book
            }
            val inner = Archives.extract(book.file, BookFormat.detect(book.file), temp) { it == book.entry }[book.entry]
                ?: throw BookException(BookError.MISSING)
            val format = BookImporter.prepare(inner, temp)
            // Only one of the two is needed from now on.
            if (format.isUnpacked) {
                if (!File(temp, BookImporter.CONTENT).renameTo(book.content)) throw BookException(BookError.IO)
            } else {
                Phone.find(book.file)?.let { inner.setLastModified(it.modified) }
                if (!inner.renameTo(book.source)) throw BookException(BookError.IO)
            }
            // Until now it was known by its name only.
            if (format != book.format) write(book.dir, properties(book.dir).apply { setProperty("format", format.name) })
            return readMeta(book.dir)
        } finally {
            temp.deleteRecursively()
        }
    }

    /** What was unpacked can be made again from the file on the phone at any time. */
    private val StoredBook.isRemade get() = file != null && (entry != null || format.isUnpacked)

    /** So only the latest few are kept, and fewer when they are large. */
    private fun forgetOldContent() {
        var size = 0L
        list().filter { it.isRemade && it.isReady }
            .sortedByDescending { it.dir.lastModified() }
            .forEachIndexed { i, book ->
                val unpacked = listOfNotNull(book.content, book.source.takeIf { book.entry != null })
                size += unpacked.sumOf { it.walk().filter(File::isFile).sumOf(File::length) }
                if (i > 0 && (i >= KEPT_UNPACKED || size > KEPT_SIZE)) unpacked.forEach(File::deleteRecursively)
            }
    }

    /** Takes [book] out of the library because the reader wants that: a scan leaves it out from now on, wherever its file lies. */
    fun removeByHand(book: StoredBook) {
        removed.books += marksOf(book)
        remove(book)
    }

    /** What a scan would know [book] by, each with the print of the archive it lies in. */
    private fun marksOf(book: StoredBook): Map<String, String> = when {
        book.file == null -> listOfNotNull(runCatching { properties(book.dir).getProperty("copyOf") ?: fingerprint(book.source) }.getOrNull()).associateWith { "" }
        book.entry != null -> mapOf(book.id to runCatching { fingerprint(book.file) }.getOrDefault(""))
        else -> listOfNotNull(book.id, book.print).associateWith { "" }
    }

    /** Takes [book] out of the library because its file is gone. It may come back like any other, see [removeByHand]. */
    fun remove(book: StoredBook) {
        synchronized(known) {
            forgetKnown(book.id)
            book.dir.deleteRecursively()
        }
    }

    /** Takes [book] out of the library until [putBack] or [forgetSetAside]. */
    fun setAside(book: StoredBook) {
        synchronized(known) {
            forgetKnown(book.id)
            if (!book.dir.renameTo(File(root, ASIDE + book.id))) book.dir.deleteRecursively()
        }
    }

    fun putBack() = setAside().forEach { dir ->
        val target = File(root, dir.name.removePrefix(ASIDE))
        // It may have been found again in the meantime.
        if (target.exists() || !dir.renameTo(target)) dir.deleteRecursively()
    }

    fun forgetSetAside() = setAside().forEach { it.deleteRecursively() }

    private fun setAside(): List<File> = root.listFiles { dir -> dir.name.startsWith(ASIDE) }.orEmpty().toList()

    /** A new directory that is deleted after use. */
    private fun passingDir(prefix: String): File {
        val dir = File(root, "$prefix${System.nanoTime()}")
        synchronized(passing) { passing += dir.name }
        dir.mkdirs()
        return dir
    }

    /** Deletes what was left behind when the app was closed while it added books. Safe at any time: nothing made since the app started is touched. */
    fun forgetUnfinished() {
        val dirs = root.listFiles { dir -> dir.name.startsWith(IMPORT) || dir.name.startsWith(LOOK) }.orEmpty()
        dirs.filter { synchronized(passing) { it.name !in passing } }.forEach(File::deleteRecursively)
    }

    private fun copy(open: () -> InputStream?, target: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = open() ?: throw BookException(BookError.IO)
        input.use { source ->
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = source.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
            }
        }
        return digest.digest().toId()
    }

    /** Notes the pages of a picture book next to it. Returns the layout to remember. */
    private fun saveLayout(book: TextBook, dir: File): String {
        val pages = PictureBooks.pages(book) ?: return TEXT
        File(dir, PAGES).writeText(pages.joinToString("\n"))
        return PAGES
    }

    /** Looked up when a book is first opened: it means reading through the book. */
    private fun withLayout(book: StoredBook): StoredBook {
        val meta = properties(book.dir)
        if (!book.format.isText || meta.containsKey("layout")) return book
        meta.setProperty("layout", book.openFiles().use { saveLayout(TextBookParser.parse(it), book.dir) })
        write(book.dir, meta)
        return readMeta(book.dir)
    }

    private fun saveMeta(dir: File, title: String, author: String?, format: BookFormat, file: File? = null, isComic: Boolean = false, entry: String? = null, print: String? = null, copyOf: String? = null) {
        val meta = Properties()
        meta.setProperty("title", title)
        author?.let { meta.setProperty("author", it) }
        meta.setProperty("format", format.name)
        // A file that changed keeps its place among the books.
        val added = runCatching { properties(dir).getProperty("added") }.getOrNull() ?: System.currentTimeMillis().toString()
        meta.setProperty("added", added)
        if (isComic) meta.setProperty("comic", "true")
        entry?.let { meta.setProperty("entry", it) }
        print?.let { meta.setProperty("print", it) }
        copyOf?.let { meta.setProperty("copyOf", it) }
        if (file != null) {
            meta.setProperty("path", file.path)
            Phone.find(file)?.let {
                meta.setProperty("size", it.size.toString())
                meta.setProperty("modified", it.modified.toString())
            }
        }
        write(dir, meta)
    }

    private fun write(dir: File, meta: Properties) {
        val temp = File(dir, "$META.new")
        temp.writer().use { meta.store(it, null) }
        synchronized(known) {
            forgetKnown(dir.name)
            if (!temp.renameTo(File(dir, META))) throw IOException("rename")
        }
    }

    private fun properties(dir: File) = File(dir, META).reader().use { Properties().apply { load(it) } }

    private fun readMeta(dir: File): StoredBook {
        val meta = properties(dir)
        val format = BookFormat.valueOf(meta.getProperty("format"))
        val layout = meta.getProperty("layout")
        return StoredBook(
            id = dir.name,
            title = meta.getProperty("title"),
            author = meta.getProperty("author"),
            format = format,
            dir = dir,
            hasPages = !format.isText || layout == PAGES,
            file = meta.getProperty("path")?.let(::File),
            isComic = when {
                format == BookFormat.PDF -> false
                !format.isText -> true
                layout != null -> layout == PAGES
                else -> meta.getProperty("comic") == "true"
            },
            addedAt = meta.getProperty("added")?.toLongOrNull() ?: 0,
            entry = meta.getProperty("entry"),
            print = meta.getProperty("print"),
        )
    }

    companion object {
        const val SOURCE = "book"
        internal const val PAGES = "pages"
        private const val TEXT = "text"
        private const val PIECE = 16 * 1024L
        private const val KEPT_UNPACKED = 5
        private const val KEPT_SIZE = 300 * 1024 * 1024L
        private const val MAX_LOOK = 64 * 1024 * 1024L
        private const val ASIDE = ".aside-"
        private const val IMPORT = ".import-"
        private const val LOOK = ".look-"
        private const val META = "meta.properties"
    }
}
