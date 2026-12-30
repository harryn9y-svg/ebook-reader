package com.ann.ebookreader.pages

/**
 * What is on screen at once when pages are turned: one page, or two beside each other like in an open book.
 * The cover and pages that are wider than high stay alone. Pages count from 0.
 */
class Sheets(ratios: List<Float>, val two: Boolean) {

    private val sheets: List<IntRange> = buildList {
        fun canPair(page: Int) = two && page in 1..ratios.lastIndex && ratios[page] >= 1
        var page = 0
        while (page < ratios.size) {
            val last = if (canPair(page) && canPair(page + 1)) page + 1 else page
            add(page..last)
            page = last + 1
        }
    }

    private val ofPage = IntArray(ratios.size).also { of -> sheets.forEachIndexed { i, pages -> pages.forEach { of[it] = i } } }

    val size: Int get() = sheets.size

    /** The pages of a sheet in the order they are read. */
    operator fun get(sheet: Int): IntRange = sheets[sheet]

    /** How many pages [sheet] has, 0 when there is no such sheet. */
    fun pagesOn(sheet: Int): Int = sheets.getOrNull(sheet)?.count() ?: 0

    /** The sheet with [page], or the nearest one. */
    fun of(page: Int): Int = if (ofPage.isEmpty()) 0 else ofPage[page.coerceIn(0, ofPage.lastIndex)]

    companion object {
        /** Whether two pages fit beside each other in a space given in dp. The page of text books decides alike, see reader.js. */
        fun fit(width: Float, height: Float) = width > height && width >= NARROWEST

        private const val NARROWEST = 560
    }
}
