package com.ann.ebookreader

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Window
import android.view.WindowManager

/** Keeps the screen on while a book is open, until nobody has touched it for a long time and it does not go on by itself. */
class ScreenLight(private val window: Window) {

    private val handler = Handler(Looper.getMainLooper())
    private var onTouch: (() -> Unit)? = null

    private var touchedAt = 0L

    private val sleep = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    /** The book scrolls or turns its pages by itself, which needs no touches. */
    var isRunning = false
        set(value) {
            if (field == value) return
            field = value
            if (onTouch != null) waitForTouch()
        }

    /** [onTouch] is called at every touch until [letGo]. */
    fun keepOn(onTouch: () -> Unit) {
        this.onTouch = onTouch
        touched()
    }

    fun letGo() {
        onTouch = null
        isRunning = false
        handler.removeCallbacks(sleep)
        sleep.run()
    }

    fun touched() {
        val listener = onTouch ?: return
        listener()
        touchedAt = SystemClock.uptimeMillis()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        waitForTouch()
    }

    private fun waitForTouch() {
        handler.removeCallbacks(sleep)
        // In the past when it ran for long: then at once.
        if (!isRunning) handler.postAtTime(sleep, touchedAt + UNTOUCHED)
    }

    private companion object {
        /** Whoever fell asleep over the book should not find the battery empty. */
        const val UNTOUCHED = 10 * 60_000L
    }
}
