package com.ann.ebookreader.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRunTest {

    private var now = 0L
    private val auto = AutoRun { now }

    @Test
    fun aTapPausesAndGoesOn() {
        assertFalse("the tap is for the page", auto.tap())
        auto.start()
        assertNotNull(auto.tip)
        assertTrue(auto.tap())
        assertTrue(auto.isPaused)
        assertNull(auto.tip)
        assertTrue(auto.tap())
        assertTrue(auto.isRunning)
        assertNull("known by now", auto.tip)
    }

    @Test
    fun pausesWhenNobodyTouchesThePhone() {
        auto.start()
        now += AutoRun.IDLE - 1
        auto.check()
        assertTrue(auto.isRunning)
        auto.touched()
        now += AutoRun.IDLE - 1
        auto.check()
        assertTrue(auto.isRunning)
        now += 1
        auto.check()
        assertTrue(auto.isPaused && auto.isIdle)
        auto.resume()
        auto.check()
        assertTrue(auto.isRunning && !auto.isIdle)
    }

    @Test
    fun leavingTheAppDoesNotSwitchItOn() {
        auto.pause()
        assertEquals(AutoRun.Phase.OFF, auto.phase)
    }

    @Test
    fun aSlowPageStillMoves() {
        val drift = Drift()
        // A minute of 120 frames per second.
        val steps = List(7200) { drift.step(1_000_000_000L / 120, 16.5f) }
        assertEquals(990.0, steps.sum().toDouble(), 1.0)
        assertTrue(steps.all { it in 0..1 })
    }

    @Test
    fun aLongFrameIsNoJump() {
        assertEquals(5, Drift().step(3_000_000_000L, 100f))
    }
}
