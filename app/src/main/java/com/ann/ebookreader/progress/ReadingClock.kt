package com.ann.ebookreader.progress

/**
 * Counts the time really spent on a book. A screen that is on but not touched for [IDLE] stops
 * counting, unless the book goes on by itself; reading aloud counts for as long as it goes on. Times are milliseconds of any steady clock.
 */
class ReadingClock(private var last: Long) {

    private var touched = last
    private var rest = 0L

    /** The book is on screen. */
    var visible = false
    var speaking = false

    /** Scrolls or turns its pages by itself. */
    var running = false

    fun touch(now: Long) {
        touched = now
    }

    /** Whole seconds read since the last call. Must be called at least every [LONGEST_STEP] and before any change of state. */
    fun take(now: Long): Int {
        val counts = speaking || (visible && (running || now - touched < IDLE))
        // A longer step means the phone was asleep.
        if (counts) rest += (now - last).coerceIn(0, LONGEST_STEP)
        last = now
        return (rest / 1000).toInt().also { rest -= it * 1000L }
    }

    companion object {
        /** Long enough for a full page in a language one is still learning. */
        const val IDLE = 5 * 60_000L
        const val LONGEST_STEP = 30_000L
    }
}
