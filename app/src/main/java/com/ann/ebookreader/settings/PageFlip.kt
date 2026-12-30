package com.ann.ebookreader.settings

/** How long paper takes to turn over. Without it the next page is there at once. */
enum class PageFlip(val millis: Int) { SLOW(800), NORMAL(500), FAST(280), OFF(0) }

/** Paper let go by a finger goes on at the finger's own speed. */
object FlipSpring {
    /** For a spring without bounce that has as good as come to rest after [millis]. */
    fun stiffness(millis: Int): Float = (6000f / millis.coerceAtLeast(100)).let { it * it }
}
