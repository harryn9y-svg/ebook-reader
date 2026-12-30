package com.ann.ebookreader.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageJumpTest {

    @Test
    fun readsPagesAndPercentages() {
        assertEquals(12, PageJump.parse("12", percent = false, pageCount = 340))
        assertEquals(1, PageJump.parse("0", percent = true, pageCount = 340))
        assertEquals(340, PageJump.parse("100", percent = true, pageCount = 340))
        assertEquals(51, PageJump.parse("50", percent = true, pageCount = 101))
        assertEquals(1, PageJump.parse("70", percent = true, pageCount = 1))
    }

    @Test
    fun rejectsPlacesThatDoNotExist() {
        for (text in listOf("", "0", "341", "9999999999")) assertNull(PageJump.parse(text, percent = false, pageCount = 340))
        assertNull(PageJump.parse("101", percent = true, pageCount = 340))
    }

    @Test
    fun showsWhatItReads() {
        for (page in 1..80) assertEquals(page, PageJump.parse(PageJump.show(page, true, 80), true, 80))
        assertEquals("100", PageJump.show(1, percent = true, pageCount = 1))
    }

    @Test
    fun offersTheWayBackOnlyNearTheTarget() {
        assertTrue(PageJump.offersBack(target = 100, page = 95))
        assertTrue(PageJump.offersBack(target = 100, page = 105))
        assertFalse(PageJump.offersBack(target = 100, page = 106))
    }
}
