package com.ann.ebookreader.progress

import android.os.SystemClock
import com.ann.ebookreader.storage.Saved
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Adds the time spent on one open book to the log. Call from the main thread. */
class ReadingSession(
    private val book: String,
    private val title: String,
    private val log: Saved<ReadingLog>,
    private val places: ReadingPlaces,
) {
    private val clock = ReadingClock(now())
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    init {
        scope.launch {
            var steps = 0
            while (true) {
                delay(STEP)
                // Written about once a minute, so little is lost if the phone dies.
                count(write = ++steps % 6 == 0)
            }
        }
    }

    fun touched() = clock.touch(now())

    fun setVisible(visible: Boolean) {
        count(write = !visible)
        clock.visible = visible
        if (visible) touched()
    }

    fun setSpeaking(speaking: Boolean) {
        count(write = false)
        clock.speaking = speaking
        touched()
    }

    /** Not a touch: it may have stopped because there was none for long. */
    fun setRunning(running: Boolean) {
        count(write = false)
        clock.running = running
    }

    fun close() {
        count(write = true)
        scope.cancel()
    }

    private fun count(write: Boolean) {
        val seconds = clock.take(now())
        if (seconds == 0 && !write) return
        val today = LocalDate.now().toEpochDay()
        val progress = places[book].progress
        log.change(write) {
            (if (seconds > 0) it.read(today, book, title, seconds) else it).reached(today, book, progress)
        }
    }

    private fun now() = SystemClock.elapsedRealtime()

    private companion object {
        const val STEP = 10_000L
    }
}
