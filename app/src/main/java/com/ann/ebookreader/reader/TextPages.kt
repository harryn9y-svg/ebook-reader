package com.ann.ebookreader.reader

/**
 * Page numbers of a book that has no pages of its own. They follow the amount of text, not the
 * screen, so a new font or margin moves a place by a page at most.
 */
class TextPages(private val sizes: List<Long>) {

    class Place(val chapter: Int, val fraction: Double)

    private val total = sizes.sum().coerceAtLeast(1)
    val count: Int = ((total + PAGE_BYTES - 1) / PAGE_BYTES).toInt().coerceAtLeast(1)

    /** Page (from 1) at [progress] between 0 and 1. */
    fun pageAt(progress: Float): Int = ((progress * count).toInt() + 1).coerceIn(1, count)

    /** Page (from 1) of the place [fraction] into [chapter]. */
    fun pageIn(chapter: Int, fraction: Double): Int =
        pageAt(((sizes.take(chapter).sum() + fraction * (sizes.getOrNull(chapter) ?: 0)) / total).toFloat())

    fun place(page: Int): Place {
        // A little into the page, so that rounding never lands on the one before.
        var offset = (page.coerceIn(1, count) - 1 + 0.05) / count * total
        sizes.forEachIndexed { i, size ->
            if (offset < size) return Place(i, offset / size)
            offset -= size
        }
        return Place(sizes.lastIndex.coerceAtLeast(0), 1.0)
    }

    private companion object {
        /** About one printed page of Vietnamese text with its markup. */
        const val PAGE_BYTES = 2400L
    }
}
