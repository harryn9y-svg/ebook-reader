package com.ann.ebookreader.book

/** A table of contents with the page, from 1, on which each entry starts. */
data class Contents(val entries: List<TocEntry> = emptyList(), val pages: List<Int> = emptyList()) {

    /** The entry [page] belongs to, or -1 before the first one. */
    fun indexAt(page: Int): Int {
        val start = pages.filter { it <= page }.maxOrNull() ?: return -1
        return pages.indexOf(start)
    }

    /** Page of the chapter after the one [page] belongs to. */
    fun nextStart(page: Int): Int? = pages.filter { it > page }.minOrNull()

    /** Page on which the chapter of [page] begins, or the one before when it is that page already. */
    fun previousStart(page: Int): Int? = pages.filter { it < page }.maxOrNull()

    fun titleAt(page: Int): String? = entries.getOrNull(indexAt(page))?.title
}
