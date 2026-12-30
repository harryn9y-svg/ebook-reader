package com.ann.ebookreader.reader

import kotlin.math.abs
import kotlin.math.roundToInt

/** Turns what is typed in the "go to" sheet into a page, and back. */
object PageJump {

    /** Page (from 1) for a page number or a percentage, or null when there is no such place. */
    fun parse(text: String, percent: Boolean, pageCount: Int): Int? {
        val number = text.toIntOrNull() ?: return null
        if (!percent) return number.takeIf { it in 1..pageCount }
        if (number !in 0..100) return null
        return (1 + number / 100.0 * (pageCount - 1)).roundToInt()
    }

    /** Whether going back is still of use at [page], after a jump to [target]. */
    fun offersBack(target: Int, page: Int): Boolean = abs(page - target) <= 5

    fun show(page: Int, percent: Boolean, pageCount: Int): String = when {
        !percent -> page.toString()
        pageCount <= 1 -> "100"
        else -> ((page - 1) * 100.0 / (pageCount - 1)).roundToInt().toString()
    }
}
