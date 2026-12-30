package com.ann.ebookreader

import android.view.KeyEvent

/** Lends the volume keys of the phone to the book on screen. */
class VolumeKeys {

    /** Gets true for the key that makes it louder. Null while the keys are left to the volume. */
    var onPress: ((louder: Boolean) -> Unit)? = null

    /** The keys that went down for the book: until they are up again the phone must not hear of them. */
    private val taken = mutableSetOf<Boolean>()

    /** True when the phone should do nothing about [event]. */
    fun take(event: KeyEvent): Boolean {
        val louder = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> true
            KeyEvent.KEYCODE_VOLUME_DOWN -> false
            else -> return false
        }
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> down(louder, isRepeat = event.repeatCount > 0)
            KeyEvent.ACTION_UP -> up(louder)
            else -> false
        }
    }

    /** A key that is held turns one page only. */
    fun down(louder: Boolean, isRepeat: Boolean): Boolean {
        if (isRepeat) return louder in taken
        val press = onPress
        if (press == null) {
            taken -= louder
            return false
        }
        taken += louder
        press(louder)
        return true
    }

    fun up(louder: Boolean): Boolean = taken.remove(louder)
}
