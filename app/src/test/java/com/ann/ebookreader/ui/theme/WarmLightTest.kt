package com.ann.ebookreader.ui.theme

import androidx.compose.ui.graphics.Color
import com.ann.ebookreader.settings.ReaderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmLightTest {

    private fun light(warmth: Int, on: Boolean = true) = warmLight(ReaderSettings(warm = on, warmth = warmth))

    @Test
    fun changesNothingWhileItIsOff() {
        assertEquals(Color.White, light(100, on = false))
        assertNull(unlit(Color.White))
    }

    @Test
    fun takesAwayMoreBlueThanGreenAndMoreAtEveryStep() {
        val lights = ReaderSettings.WARMTH.values.map { light(it) }
        for (one in lights) assertTrue(one.red == 1f && one.blue < one.green && one.green < 1f)
        for ((less, more) in lights.zipWithNext()) assertTrue(more.blue < less.blue && more.green < less.green)
        assertEquals(0.75f, lights.last().green, 0.01f)
        assertEquals(0.35f, lights.last().blue, 0.01f)
    }

    @Test
    fun isRememberedAndKeptWithinItsSteps() {
        val settings = ReaderSettings(warm = true, warmth = 65)
        assertEquals(settings, ReaderSettings().with(settings.toMap()))
        assertEquals(100, ReaderSettings().with(mapOf("warmth" to "300")).warmth)
        assertEquals(30, ReaderSettings().warmth)
        assertEquals((5..100 step 5).toList(), ReaderSettings.WARMTH.values.toList())
    }
}
