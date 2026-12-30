package com.ann.ebookreader.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {

    private var now = 5_000L
    private val timer = SleepTimer { now }

    private fun wait(seconds: Int) {
        now += seconds * 1000L
    }

    @Test
    fun pausingStopsTheCount() {
        timer.run(true)
        timer.set(SleepTime.QUARTER)
        wait(60)
        assertEquals(14 * 60, timer.secondsLeft)
        timer.run(false)
        wait(3600)
        assertEquals(14 * 60, timer.secondsLeft)
        timer.run(true)
        wait(14 * 60 - 1)
        assertFalse(timer.isOver)
        wait(1)
        assertTrue(timer.isOver)
    }

    @Test
    fun choosingAgainStartsOver() {
        timer.run(true)
        timer.set(SleepTime.QUARTER)
        wait(800)
        timer.set(SleepTime.HALF)
        assertEquals(1800, timer.secondsLeft)
    }

    @Test
    fun offAndEndOfChapterNeverRunOut() {
        timer.run(true)
        for (time in listOf(null, SleepTime.CHAPTER)) {
            timer.set(time)
            wait(9999)
            assertFalse(timer.isOver)
            assertEquals(0, timer.secondsLeft)
        }
    }
}
