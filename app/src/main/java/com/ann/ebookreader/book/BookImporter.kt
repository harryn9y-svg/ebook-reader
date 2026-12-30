package com.ann.ebookreader.book

import java.io.File

/** Turns an incoming file into something the reader can open instantly. */
object BookImporter {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic")

    /** Checks [source] and, unless it can be read as it is, unpacks or converts it into [CONTENT] inside [dir]. */
    fun prepare(source: File, dir: File, format: BookFormat = BookFormat.detect(source)): BookFormat {
        when (format) {
            BookFormat.KINDLE -> {
                val out = File(dir, CONTENT).apply { mkdirs() }
                check(NativeBooks.unpackKindle(source, out), BookError.DRM)
                MobiSplitter.split(out)
                TextBookParser.parse(DirBookFiles(out))
            }
            BookFormat.RAR_COMIC, BookFormat.SEVEN_COMIC -> {
                val out = File(dir, CONTENT).apply { mkdirs() }
                val pages = Archives.extract(source, format, out, ::isPage)
                if (pages.isEmpty()) throw BookException(BookError.EMPTY)
                // Rename to the reading order, original names are not needed afterwards.
                pages.entries.sortedWith(compareBy(NaturalOrder) { it.key })
                    .forEachIndexed { page, (_, file) -> file.renameTo(File(out, "p%05d".format(java.util.Locale.ROOT, page))) }
            }
            BookFormat.EPUB -> ZipBookFiles(source).use(TextBookParser::parse)
            BookFormat.ZIP_COMIC -> ZipBookFiles(source).use { if (comicPages(it).isEmpty()) throw BookException(BookError.EMPTY) }
            BookFormat.PDF -> Unit
            BookFormat.FB2, BookFormat.DOCX, BookFormat.TXT -> {
                val out = File(dir, CONTENT).apply { mkdirs() }
                when (format) {
                    BookFormat.FB2 -> Fb2.convert(source, out)
                    BookFormat.DOCX -> Docx.convert(source, out)
                    else -> PlainText.convert(source, out)
                }
            }
        }
        return format
    }

    fun comicPages(files: BookFiles): List<String> = files.names.filter(::isPage).sortedWith(NaturalOrder)

    fun isPage(name: String) = !isHidden(name) && name.substringAfterLast('.', "").lowercase() in imageExtensions

    /** Made by a computer for itself. */
    fun isHidden(name: String) = name.substringAfterLast('/').startsWith(".") || name.startsWith("__MACOSX")

    internal fun check(code: Int, encrypted: BookError) {
        when (code) {
            0 -> Unit
            1 -> throw BookException(BookError.IO)
            3 -> throw BookException(encrypted)
            4 -> throw BookException(BookError.UNSUPPORTED)
            else -> throw BookException(BookError.CORRUPT)
        }
    }

    const val CONTENT = "content"
}
