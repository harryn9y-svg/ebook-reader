package com.ann.ebookreader.pages

import kotlin.math.ceil
import kotlin.math.roundToInt

/** A long page in [count] parts of the same height, one below the other. Only those near the screen are drawn. */
data class Strip(val count: Int) {

    /** Where part [i] begins, of a picture that is [size] high and shown without [crop]. It ends where the next one begins. */
    fun edge(i: Int, size: Int, crop: Crop = Crop.NONE): Int = (size * (crop.top + crop.height * i / count)).roundToInt()

    /** The parts that lie between [from] and [to], which count from the top of the page and may be beyond it. Null when none does. */
    fun between(from: Float, to: Float, height: Float): IntRange? {
        if (height <= 0 || to <= 0 || from >= height || to <= from) return null
        val part = height / count
        return (from / part).toInt().coerceIn(0, count - 1)..(ceil(to / part).toInt() - 1).coerceIn(0, count - 1)
    }

    companion object {
        /** Height of a part for a width of 1. */
        private const val PART = 1.5f

        /** Null for a page that is no longer than others, or would not take more than [mostBytes] at once. */
        fun of(ratio: Float, width: Int, mostBytes: Int): Strip? {
            if (ratio < 2 * PART || 4f * width * width * ratio <= mostBytes) return null
            return Strip(ceil(ratio / PART).toInt())
        }
    }
}
