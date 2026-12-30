package com.ann.ebookreader.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetsTest {

    private fun Sheets.all() = (0 until size).map { get(it) }

    @Test
    fun uprightEveryPageStandsAlone() {
        val sheets = Sheets(List(4) { 1.5f }, two = false)
        assertEquals(listOf(0..0, 1..1, 2..2, 3..3), sheets.all())
        assertEquals(2, sheets.of(2))
    }

    @Test
    fun theCoverStandsAloneAndTheRestInPairs() {
        val sheets = Sheets(List(6) { 1.5f }, two = true)
        assertEquals(listOf(0..0, 1..2, 3..4, 5..5), sheets.all())
        assertEquals(listOf(0, 1, 1, 2, 2, 3), (0..5).map(sheets::of))
    }

    @Test
    fun aWidePageStandsAloneAndPairsGoOnAfterIt() {
        val wide = 0.7f
        assertEquals(listOf(0..0, 1..1, 2..2, 3..4), Sheets(listOf(1.5f, 1.5f, wide, 1.5f, 1.5f), two = true).all())
        assertEquals(listOf(0..0, 1..1, 2..2), Sheets(List(3) { wide }, two = true).all())
    }

    @Test
    fun everyPageIsInExactlyOneSheet() {
        val ratios = List(50) { if (it % 7 == 3) 0.7f else 1.4f }
        assertEquals(ratios.indices.toList(), Sheets(ratios, two = true).all().flatten())
    }

    @Test
    fun placesOutsideTheBookGoToTheNearestSheet() {
        val sheets = Sheets(List(5) { 1.5f }, two = true)
        assertEquals(0, sheets.of(-3))
        assertEquals(2, sheets.of(99))
        assertEquals(0, Sheets(emptyList(), two = true).of(3))
    }

    @Test
    fun twoPagesNeedAWideScreen() {
        assertTrue(Sheets.fit(800f, 320f))
        assertFalse(Sheets.fit(390f, 800f))
        // The lower half of a phone whose screen is split.
        assertFalse(Sheets.fit(390f, 300f))
    }
}
