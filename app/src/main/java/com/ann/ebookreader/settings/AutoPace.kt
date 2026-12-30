package com.ann.ebookreader.settings

/** How fast an open book goes on by itself: [value] is a step from 1 to 10 when it is scrolled, else the seconds each page stays. */
data class AutoPace(val value: Int, val isSeconds: Boolean) {

    private val steps get() = if (isSeconds) SECONDS else SPEEDS

    /** The next step, or the same at the end of them. Fewer seconds are faster. */
    fun step(faster: Boolean): AutoPace {
        val at = steps.indexOf(value) + if (faster != isSeconds) 1 else -1
        return copy(value = steps[at.coerceIn(steps.indices)])
    }

    companion object {
        val SPEEDS = (1..10).toList()
        val SECONDS = listOf(5, 10, 15, 20, 30, 45, 60)
    }
}
