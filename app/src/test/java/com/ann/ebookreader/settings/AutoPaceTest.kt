package com.ann.ebookreader.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoPaceTest {

    @Test
    fun fasterMeansMoreSpeedOrLessTime() {
        assertEquals(5, AutoPace(4, isSeconds = false).step(faster = true).value)
        assertEquals(3, AutoPace(4, isSeconds = false).step(faster = false).value)
        assertEquals(10, AutoPace(15, isSeconds = true).step(faster = true).value)
        assertEquals(20, AutoPace(15, isSeconds = true).step(faster = false).value)
    }

    @Test
    fun theStepsHaveAnEnd() {
        for (pace in listOf(AutoPace(10, false), AutoPace(5, true))) assertEquals(pace, pace.step(faster = true))
        for (pace in listOf(AutoPace(1, false), AutoPace(60, true))) assertEquals(pace, pace.step(faster = false))
    }

    @Test
    fun everyKindOfBookAndWayOfReadingHasItsOwn() {
        var settings = ReaderSettings()
        for (text in listOf(true, false)) for (paged in listOf(true, false)) {
            settings = settings.copy(pagedText = paged, pagedComic = paged)
            settings = settings.withAutoPace(text, settings.autoPace(text).step(faster = text))
        }
        assertEquals(listOf(5, 3, 10, 20), settings.run { listOf(autoSpeedText, autoSpeedComic, autoSecondsText, autoSecondsComic) })
        assertEquals("saved and read again", settings, ReaderSettings().with(settings.toMap()))
    }

    @Test
    fun whatIsNoStepIsLeftOut() {
        val read = ReaderSettings().with(mapOf("autoSecondsText" to "17", "autoSpeedComic" to "0", "autoSpeedText" to "x"))
        assertEquals(ReaderSettings(), read)
    }
}
