package com.ann.ebookreader.book

/** Manga is often sold as MOBI, AZW3 or EPUB: a "text" book whose every page is one picture. */
object PictureBooks {

    private const val MIN_PAGES = 5
    private const val LETTERS_PER_PAGE = 20

    private val head = Regex("<(head|style|script|title)\\b.*?</\\1\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val image = Regex("<(?:img|image)\\b[^>]*?\\s(?:src|xlink:href|href)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
    private val tag = Regex("<[^>]*>")
    private val entity = Regex("&#?\\w+;")

    /** The pictures of [book] in reading order, or null when it has text worth reading. */
    fun pages(book: TextBook): List<String>? {
        val pages = LinkedHashSet<String>()
        var letters = 0
        for (chapter in book.chapters) {
            val html = book.files.open(chapter.path)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: continue
            val body = head.replace(html, "")
            image.findAll(body)
                .map { Paths.resolve(chapter.path, it.groupValues[1]) }
                .filterTo(pages, book.files::exists)
            letters += entity.replace(tag.replace(body, ""), "").count(Char::isLetterOrDigit)
            // A novel is recognised within its first chapters, without reading all of it.
            if (letters > LETTERS_PER_PAGE * (pages.size + MIN_PAGES * 4)) return null
        }
        return pages.toList().takeIf { it.size >= MIN_PAGES && letters <= LETTERS_PER_PAGE * it.size }
    }
}
