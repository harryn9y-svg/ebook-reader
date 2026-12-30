package com.ann.ebookreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeysTest {

    private val keys = VolumeKeys()
    private val pressed = mutableListOf<Boolean>()

    private fun lend() {
        keys.onPress = { pressed += it }
    }

    @Test
    fun aKeyThatIsHeldTurnsOnePage() {
        lend()
        assertTrue(keys.down(louder = false, isRepeat = false))
        repeat(5) { assertTrue(keys.down(louder = false, isRepeat = true)) }
        assertTrue("or the phone would show the volume", keys.up(louder = false))
        assertEquals(listOf(false), pressed)
    }

    @Test
    fun withoutABookTheKeysAreForTheVolume() {
        assertFalse(keys.down(louder = true, isRepeat = false))
        lend()
        assertFalse("went down before the book came", keys.down(louder = true, isRepeat = true))
        assertFalse(keys.up(louder = true))
        assertEquals(emptyList<Boolean>(), pressed)
    }

    @Test
    fun aKeyStaysWithTheBookUntilItIsUp() {
        lend()
        keys.down(louder = true, isRepeat = false)
        // The press opened something.
        keys.onPress = null
        assertTrue(keys.down(louder = true, isRepeat = true))
        assertTrue(keys.up(louder = true))
        assertFalse(keys.down(louder = true, isRepeat = false))
        assertFalse(keys.up(louder = true))
    }
}
