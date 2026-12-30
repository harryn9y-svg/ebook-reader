package com.ann.ebookreader.reader

/** When reading aloud should end by itself. [minutes] is 0 for the end of the chapter. */
enum class SleepTime(val minutes: Int) { QUARTER(15), HALF(30), THREE_QUARTERS(45), HOUR(60), CHAPTER(0) }

/** Counts only while the voice is heard. [now] gives milliseconds that go on while the phone sleeps. */
class SleepTimer(private val now: () -> Long) {

    var time: SleepTime? = null
        private set
    private var left = 0L
    private var since = 0L
    private var running = false

    /** Starts from the beginning, or turns the timer off when [time] is null. */
    fun set(time: SleepTime?) {
        this.time = time
        left = (time?.minutes ?: 0) * 60_000L
        since = now()
    }

    fun run(running: Boolean) {
        left = leftNow()
        since = now()
        this.running = running
    }

    private fun leftNow() = if (running) (left - (now() - since)).coerceAtLeast(0) else left

    private val counts: Boolean get() = (time?.minutes ?: 0) > 0

    /** Rounded up, so that it shows 0 only when the time is over. */
    val secondsLeft: Int get() = if (counts) ((leftNow() + 999) / 1000).toInt() else 0

    val isOver: Boolean get() = counts && leftNow() == 0L
}
