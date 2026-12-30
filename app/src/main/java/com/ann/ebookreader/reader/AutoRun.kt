package com.ann.ebookreader.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/** An open book that goes on by itself, scrolling or turning its pages. [now] is any steady clock, in milliseconds. */
class AutoRun(private val now: () -> Long) {

    enum class Phase { OFF, RUNNING, PAUSED }

    /** Said for a moment while the book goes on: how to stop it, or how fast it is now. */
    class Tip(val isPace: Boolean)

    var phase by mutableStateOf(Phase.OFF)
        private set

    /** It paused by itself, as nobody had touched the phone for long. */
    var isIdle by mutableStateOf(false)
        private set

    var tip by mutableStateOf<Tip?>(null)
        private set

    /** A finger is on the page and moves it, or is about to. */
    var isHeld by mutableStateOf(false)

    val isRunning get() = phase == Phase.RUNNING
    val isPaused get() = phase == Phase.PAUSED

    private var touchedAt = 0L

    fun start() {
        resume()
        tip = Tip(isPace = false)
    }

    fun resume() {
        touched()
        isIdle = false
        phase = Phase.RUNNING
    }

    fun pause() {
        if (!isRunning) return
        tip = null
        phase = Phase.PAUSED
    }

    fun stop() {
        tip = null
        isIdle = false
        phase = Phase.OFF
    }

    /** A tap on the page. False when it has nothing to do with this. */
    fun tap(): Boolean {
        when (phase) {
            Phase.OFF -> return false
            Phase.RUNNING -> pause()
            Phase.PAUSED -> resume()
        }
        return true
    }

    fun touched() {
        touchedAt = now()
    }

    /** To be called now and then: whoever fell asleep should not find the battery empty and the book at its end. */
    fun check() {
        if (!isRunning || now() - touchedAt < IDLE) return
        pause()
        isIdle = true
    }

    fun tellPace() {
        tip = Tip(isPace = true)
    }

    fun onTipShown() {
        tip = null
    }

    /**
     * Moves the page a little in every frame until cancelled, or until its end. [speed] is in pixels per second. [isBusy] tells
     * that the page is still moving from a finger. [move] returns false when it can't go on.
     */
    suspend fun drift(speed: () -> Float, isBusy: () -> Boolean, move: (Int) -> Boolean) {
        val drift = Drift()
        var last = withFrameNanos { it }
        var stuckAt: Long? = null
        while (true) {
            val frame = withFrameNanos { it }
            val passed = frame - last
            last = frame
            if (isBusy() || isHeld) continue
            val pixels = drift.step(passed, speed())
            if (pixels == 0) continue
            if (move(pixels)) {
                stuckAt = null
                continue
            }
            // The page may only be waiting for what comes next.
            val since = stuckAt ?: frame.also { stuckAt = it }
            if (frame - since > STUCK) {
                stop()
                return
            }
        }
    }

    companion object {
        const val IDLE = 30 * 60_000L
        private const val STUCK = 1_000_000_000L
    }
}

/** Whole pixels to move by. What is left of them is kept, or a slow page would never move. */
class Drift {
    private var rest = 0.0

    /** [speed] is in pixels per second. */
    fun step(nanos: Long, speed: Float): Int {
        // After a frame that took long the page does not jump.
        rest += speed * nanos.coerceIn(0, LONGEST) / 1e9
        return rest.toInt().also { rest -= it }
    }

    private companion object {
        const val LONGEST = 50_000_000L
    }
}
