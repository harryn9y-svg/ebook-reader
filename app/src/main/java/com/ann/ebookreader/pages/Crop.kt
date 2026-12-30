package com.ann.ebookreader.pages

/** What is left out at each side of a page, as a part of its width or height. */
data class Crop(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    val width: Float get() = 1 - left - right
    val height: Float get() = 1 - top - bottom

    /** Height divided by width of what is left of a page that has the shape [whole]. */
    fun ratio(whole: Float): Float = whole * height / width

    /** What to leave out of a picture that shows a page without [drawn], so that this is left out of the page. Null when the picture lacks some of it. */
    fun within(drawn: Crop): Crop? {
        if (this == drawn) return NONE
        val inside = Crop(
            left = (left - drawn.left) / drawn.width,
            top = (top - drawn.top) / drawn.height,
            right = (right - drawn.right) / drawn.width,
            bottom = (bottom - drawn.bottom) / drawn.height,
        )
        return inside.takeIf { minOf(it.left, it.top) >= 0 && minOf(it.right, it.bottom) >= 0 }
    }

    companion object {
        val NONE = Crop(0f, 0f, 0f, 0f)
    }
}

/** Finds the empty margins of a page. The paper need not be white: scans are grey or yellowish, and have specks. */
object Margins {

    /** What an empty page has. It has nothing that could be shown larger. */
    val EMPTY = Crop(1f, 1f, 1f, 1f)

    /** Darker paper than this is a picture. */
    private const val DARKEST_PAPER = 150

    /** How much what is printed differs from the paper. Compressed pictures are never quite even. */
    private const val PRINT = 38

    /** A line with at most this part of it printed has nothing but a speck. */
    private const val SPECK = 0.004f

    /** Scans often have a dark line where the paper ended. */
    private const val RIM = 0.01f

    /** [light] holds the pixels row by row, from 0 to 255. */
    fun find(light: IntArray, width: Int, height: Int): Crop {
        val paper = paper(light, width, height)
        if (paper < DARKEST_PAPER) return Crop.NONE
        val rimX = (width * RIM).toInt()
        val rimY = (height * RIM).toInt()

        // Lines are looked at without the rim, which would make a speck of each of them.
        fun isEmptyRow(y: Int, from: Int, to: Int) = (from until to).count { paper - light[y * width + it] > PRINT } <= (to - from) * SPECK
        fun isEmptyColumn(x: Int, from: Int, to: Int) = (from until to).count { paper - light[it * width + x] > PRINT } <= (to - from) * SPECK

        val rows = rimY until height - rimY
        val top = rows.firstOrNull { !isEmptyRow(it, rimX, width - rimX) } ?: return EMPTY
        val bottom = rows.last { !isEmptyRow(it, rimX, width - rimX) }
        val columns = rimX until width - rimX
        // Only as high as what is printed, where even one thin line up the page counts.
        val left = columns.firstOrNull { !isEmptyColumn(it, top, bottom + 1) } ?: return Crop.NONE
        val right = columns.last { !isEmptyColumn(it, top, bottom + 1) }

        // Printed right from the rim on: the rim belongs to it.
        fun part(size: Int, rim: Int, all: Int) = if (size <= rim) 0f else size.toFloat() / all
        return Crop(
            left = part(left, rimX, width),
            top = part(top, rimY, height),
            right = part(width - 1 - right, rimX, width),
            bottom = part(height - 1 - bottom, rimY, height),
        )
    }

    /** How light the paper is: what the edges of the page mostly are, when at least two of them are light. */
    private fun paper(light: IntArray, width: Int, height: Int): Int {
        val x = (width * RIM).toInt()
        val y = (height * RIM).toInt()
        val edges = listOf(
            IntArray(width) { light[y * width + it] },
            IntArray(width) { light[(height - 1 - y) * width + it] },
            IntArray(height) { light[it * width + x] },
            IntArray(height) { light[it * width + width - 1 - x] },
        )
        // The lightest edge but one: the margins of a page that is drawn up to two of its edges still count.
        return edges.map { edge -> edge.also(IntArray::sort)[edge.size / 2] }.sorted()[2]
    }
}

/** How much is cut from each page of a book. */
object Crops {
    private const val SAMPLES = 10

    /** Stays around what is on the page. */
    private const val AIR = 0.008f
    private const val LEAST = 0.01f
    private const val MOST = 0.25f

    private const val UNLIKE = 0.05f

    /** Pictures higher than this are pieces of a strip. */
    private const val TALL = 2.5f

    private fun isStrip(whole: List<Float>) = whole.sorted().getOrElse(whole.size / 2) { 1f } > TALL

    /** Whether the [samples] tell how all pages are cut. */
    fun areAlike(whole: List<Float>, text: Boolean): Boolean = text || isStrip(whole)

    /**
     * What to cut from each page. [margins] are those found so far, null for a page that was not looked at; [whole] are
     * the ratios of the full pages. The pages of a comic are cut one by one. Those of a [text] are cut alike as far as
     * they can be, or the letters would change their size from page to page. So are the pieces of a strip, whose
     * empty rows are pauses and stay.
     */
    fun of(margins: List<Crop?>, whole: List<Float>, text: Boolean): List<Crop> {
        val strip = isStrip(whole)
        val cuts = margins.map { it?.takeIf { found -> found != Margins.EMPTY }?.cut() }
        if (!areAlike(whole, text)) return cuts.map { it ?: Crop.NONE }
        val samples = samples(whole.size)
        if (samples.any { margins[it] == null }) return whole.map { Crop.NONE }
        val looked = samples.filter { cuts[it] != null }
        val usual = usual(looked.associateWith { cuts[it] ?: Crop.NONE }, ofAll = strip)
        if (!strip && looked.isNotEmpty()) {
            // Scanned pictures rather than text: many pages drawn up to their edges would leave the others uncut.
            val own = looked.map { page -> cuts[page]?.let { it.left + it.right } ?: 0f }.sorted()[looked.size / 2]
            if (own - (usual[0].left + usual[0].right) > UNLIKE) return cuts.map { it ?: Crop.NONE }
        }
        return cuts.mapIndexed { page, cut ->
            val common = usual[page % 2]
            if (cut == null) return@mapIndexed Crop.NONE
            Crop(
                left = minOf(cut.left, common.left),
                top = if (strip) 0f else minOf(cut.top, common.top),
                right = minOf(cut.right, common.right),
                bottom = if (strip) 0f else minOf(cut.bottom, common.bottom),
            )
        }
    }

    /** The pages that tell what is usual in a book with [count] pages: as many left ones as right ones. */
    fun samples(count: Int): List<Int> = (0 until count).groupBy { it % 2 }.values.flatMap { pages ->
        val some = minOf(SAMPLES / 2, pages.size)
        // From the middle of equal parts of the book, as its first and last pages are often unlike the others.
        List(some) { pages[(pages.size * (2 * it + 1)) / (2 * some)] }
    }.sorted()

    private fun Crop.cut() = Crop(cut(left), cut(top), cut(right), cut(bottom))

    private fun cut(margin: Float): Float = (margin - AIR).let { if (it < LEAST) 0f else it.coerceAtMost(MOST) }

    /** What can be cut from most pages, or from all of them: for the 1st, 3rd, 5th... page and for the others. */
    private fun usual(looked: Map<Int, Crop>, ofAll: Boolean): List<Crop> {
        val all = looked.values.toList()
        if (all.isEmpty()) return listOf(Crop.NONE, Crop.NONE)
        // Pages in the way of the others, one in four or so, are cut less.
        fun common(pages: List<Crop>, side: (Crop) -> Float) = pages.map(side).sorted()[if (ofAll) 0 else pages.size / 4]
        val top = common(all, Crop::top)
        val bottom = common(all, Crop::bottom)
        val sides = listOf(0, 1).map { rest ->
            val pages = if (ofAll) all else looked.filterKeys { it % 2 == rest }.values.toList().takeIf { it.size >= 3 } ?: all
            common(pages, Crop::left) to common(pages, Crop::right)
        }
        val cut = sides.minOf { it.first + it.second }
        return sides.map { (left, right) ->
            val part = if (cut == 0f) 0f else cut / (left + right)
            Crop(left * part, top, right * part, bottom)
        }
    }
}
