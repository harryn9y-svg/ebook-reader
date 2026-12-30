package com.ann.ebookreader.settings

import kotlin.math.min
import kotlin.math.roundToInt

/** The shape a page of a comic or PDF gets that is turned, as wide : high. It is pulled to it, never cut. */
enum class PageRatio(val wide: Int, val high: Int) {
    ORIGINAL(0, 0), R3_4(3, 4), R2_3(2, 3), R9_16(9, 16), R9_18(9, 18), R9_20(9, 20);

    /** The largest width and height on a screen for a page [own] times as high as wide. */
    fun size(width: Int, height: Int, own: Float): Pair<Int, Int> {
        // Two pages side by side would be pulled beyond recognition.
        val shape = if (this == ORIGINAL || own < 1) own.coerceIn(0.01f, 100f) else high.toFloat() / wide
        val fitting = min(width, (height / shape).roundToInt()).coerceAtLeast(1)
        return fitting to (fitting * shape).roundToInt().coerceIn(1, height.coerceAtLeast(1))
    }

    companion object {
        /** All of them, by their order. */
        val SCALE = Scale(0..entries.lastIndex, 1)
    }
}
