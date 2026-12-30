package com.ann.ebookreader.progress

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingClockTest {

    private var now = 1_000_000L
    private val clock = ReadingClock(now)

    private fun pass(seconds: Int): Int {
        var read = 0
        repeat(seconds / 10) {
            now += 10_000
            read += clock.take(now)
        }
        return read
    }

    @Test
    fun countsOnlyWhileTheBookIsVisible() {
        assertEquals(0, pass(60))
        clock.touch(now)
        clock.visible = true
        assertEquals(60, pass(60))
        clock.visible = false
        assertEquals(0, pass(60))
    }

    @Test
    fun stopsWhenNobodyTouchesTheScreen() {
        clock.visible = true
        assertEquals(290, pass(3600))
        clock.touch(now)
        assertEquals(60, pass(60))
    }

    @Test
    fun readingAloudCountsWithTheScreenOff() {
        clock.speaking = true
        assertEquals(1200, pass(1200))
    }

    @Test
    fun aBookThatGoesOnByItselfIsReadWithoutTouches() {
        clock.visible = true
        clock.running = true
        assertEquals(1200, pass(1200))
        clock.running = false
        assertEquals("nobody touched it", 0, pass(60))
        clock.running = true
        clock.visible = false
        assertEquals(0, pass(60))
    }

    @Test
    fun theTimeAsleepIsNotRead() {
        clock.speaking = true
        now += 3_600_000
        assertEquals(30, clock.take(now))
    }

    @Test
    fun partsOfSecondsAreKept() {
        clock.speaking = true
        assertEquals(5, (1..10).sumOf { now += 500; clock.take(now) })
    }
}
