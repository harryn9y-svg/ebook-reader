package com.ann.ebookreader.book

import java.io.File

/** Detected from the content, never from the extension: .azw and .prc files in the wild are often mislabelled. */
enum class BookFormat {
    EPUB,
    PDF,
    KINDLE,
    ZIP_COMIC,
    RAR_COMIC,
    SEVEN_COMIC,
    FB2,
    DOCX,
    TXT,
    ;

    /** Made of HTML chapters. */
    val isText get() = this == EPUB || this == KINDLE || isConverted

    /** Written anew as HTML chapters before it is read. */
    val isConverted get() = this == FB2 || this == DOCX || this == TXT

    /** Cannot be read in place: the content is unpacked first. */
    val isUnpacked get() = this == KINDLE || this == RAR_COMIC || this == SEVEN_COMIC || isConverted

    /** Holds files, which may also be whole books. */
    val isArchive get() = this == ZIP_COMIC || this == RAR_COMIC || this == SEVEN_COMIC

    companion object {
        private const val HEADER_SIZE = 1100

        /** The [name] only matters for plain text, which has nothing else to know it by: a damaged PDF is no text. */
        fun detect(file: File, name: String = file.name): BookFormat {
            val head = Phone.open(file).use { it.channel.bytes(0, minOf(it.channel.size(), HEADER_SIZE.toLong()).toInt()) }
            fun has(offset: Int, magic: String): Boolean =
                head.size >= offset + magic.length && magic.indices.all { head[offset + it] == magic[it].code.toByte() }

            val start = String(head, Charsets.ISO_8859_1)
            return when {
                has(0, "PK\u0003\u0004") -> ZipBookFiles(file).use { if (it.exists("META-INF/container.xml")) EPUB else if (Docx.isDocx(it)) DOCX else ZIP_COMIC }
                has(0, "Rar!") -> RAR_COMIC
                has(0, "7z\u00BC\u00AF\u0027\u001C") -> SEVEN_COMIC
                has(60, "BOOKMOBI") || has(60, "TEXtREAd") -> KINDLE
                has(0, "CONT") || has(1, "DRMION") -> throw BookException(BookError.KFX)
                // The PDF header may be preceded by junk within the first 1024 bytes.
                start.contains("%PDF-") -> PDF
                Fb2.isFb2(start) -> FB2
                Archives.formatOf(name) == null && PlainText.isText(head) -> TXT
                else -> throw BookException(BookError.UNSUPPORTED)
            }
        }
    }
}
