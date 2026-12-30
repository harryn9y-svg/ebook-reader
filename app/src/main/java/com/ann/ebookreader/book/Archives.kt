package com.ann.ebookreader.book

import java.io.File

/** Looks into ZIP, RAR and 7Z files, which hold the pages of a comic or whole books. Blocking: call from a background thread. */
object Archives {

    /** Names that say nothing about what is inside. */
    val PLAIN = setOf("zip", "rar", "7z")
    val COMICS = setOf("cbz", "cbr", "cb7")

    /** TXT and DOCX are not among them: a note that comes with a comic is no book. */
    private val formats = mapOf(
        "epub" to BookFormat.EPUB,
        "pdf" to BookFormat.PDF,
        "mobi" to BookFormat.KINDLE,
        "prc" to BookFormat.KINDLE,
        "azw" to BookFormat.KINDLE,
        "azw3" to BookFormat.KINDLE,
        "fb2" to BookFormat.FB2,
        "cbz" to BookFormat.ZIP_COMIC,
        "cbr" to BookFormat.RAR_COMIC,
        "cb7" to BookFormat.SEVEN_COMIC,
    )

    /** More pictures than this for each book and the books are only something added to a comic. */
    private const val PICTURES_PER_BOOK = 10

    /** Paths of the files inside [file]. */
    fun names(file: File, format: BookFormat): List<String> {
        if (format == BookFormat.ZIP_COMIC) return ZipBookFiles(file).use { it.names }
        val names = ArrayList<String>()
        go(file, file.parentFile ?: file) { name ->
            names += name
            false
        }
        return names
    }

    /** Those of the [names] that are books to read; none for the pages of a comic. */
    fun books(names: List<String>): List<String> {
        val books = names.filter { !BookImporter.isHidden(it) && formatOf(it) != null }.sortedWith(NaturalOrder)
        return if (names.count(BookImporter::isPage) > books.size * PICTURES_PER_BOOK) emptyList() else books
    }

    /** By the name alone, so it may turn out to be another one. */
    fun formatOf(name: String): BookFormat? = formats[name.substringAfterLast('.', "").lowercase()]

    /** Unpacks the files that are [wanted] into [dir], in one go: many archives can only be read from the beginning. */
    fun extract(file: File, format: BookFormat, dir: File, wanted: (String) -> Boolean): Map<String, File> {
        val files = LinkedHashMap<String, File>()
        fun next(name: String) = File(dir, "${files.size}").also { files[name] = it }
        if (format == BookFormat.ZIP_COMIC) {
            ZipBookFiles(file).use { zip ->
                for (name in zip.names.filter(wanted)) {
                    zip.open(name)?.use { input -> next(name).outputStream().use(input::copyTo) }
                }
            }
        } else {
            var count = 0
            go(file, dir) { name ->
                // Two files of the same name are counted both, as they are when they are written.
                wanted(name).also { if (it) files[name] = File(dir, "${count++}") }
            }
        }
        return files
    }

    private fun go(file: File, dir: File, wants: (String) -> Boolean) {
        val code = NativeBooks.unpackArchive(file, dir) { wants(it.toString(Charsets.UTF_8)) }
        BookImporter.check(code, BookError.ENCRYPTED_ARCHIVE)
    }
}
