package com.ann.ebookreader.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TapGridTest {

    @Test
    fun cellsCoverTheWholeScreen() {
        val grid = TapGrid.DEFAULT.with(2, TapAction.NEXT_CHAPTER).with(6, TapAction.NOTHING)
        assertEquals(TapAction.PREVIOUS_PAGE, grid.at(0f, 0f))
        assertEquals(TapAction.MENU, grid.at(0.5f, 0.5f))
        assertEquals(TapAction.NEXT_CHAPTER, grid.at(0.9f, 0.1f))
        assertEquals(TapAction.NOTHING, grid.at(0.1f, 0.9f))
        assertEquals(TapAction.NEXT_PAGE, grid.at(1f, 1f))
    }

    @Test
    fun mangaGoesOnAtTheLeftUnlessArrangedByHand() {
        assertEquals(TapAction.NEXT_PAGE, TapGrid.DEFAULT.inDirection(true).at(0.1f, 0.5f))
        assertEquals(TapGrid.DEFAULT, TapGrid.DEFAULT.inDirection(false))
        val own = TapGrid.DEFAULT.with(0, TapAction.NOTHING)
        assertEquals(own, own.inDirection(true))
    }

    @Test
    fun theMenuCanAlwaysBeReached() {
        val none = (0 until 9).fold(TapGrid.DEFAULT) { grid, cell -> grid.with(cell, TapAction.NEXT_PAGE) }
        assertEquals(TapAction.MENU, none.at(0.5f, 0.5f))
        assertEquals(1, none.cells.count { it == TapAction.MENU })
    }

    @Test
    fun onlyTheLastMenuCellIsHeld() {
        assertTrue(TapGrid.DEFAULT.keepsMenu(4, TapAction.BOOKMARK))
        val one = TapGrid.DEFAULT.with(1, TapAction.NOTHING).with(7, TapAction.NOTHING)
        assertFalse(one.keepsMenu(4, TapAction.BOOKMARK))
        assertTrue(one.keepsMenu(4, TapAction.MENU))
        assertTrue(one.keepsMenu(0, TapAction.BOOKMARK))
    }

    @Test
    fun survivesBeingSaved() {
        val grid = TapGrid.DEFAULT.with(8, TapAction.NEXT_CHAPTER)
        assertEquals(grid, TapGrid.parse(grid.toString()))
        assertNull(TapGrid.parse("MENU,NEXT_PAGE"))
        assertNull(TapGrid.parse(grid.toString().replace("MENU", "X")))
    }

    @Test
    fun holdingNeedsNoMenu() {
        val hold = TapGrid.HOLD_DEFAULT.with(4, TapAction.BOOKMARK)
        assertEquals(TapAction.BOOKMARK, hold.at(0.5f, 0.5f))
        assertEquals(TapAction.NOTHING, hold.at(0.1f, 0.5f))
        assertTrue(hold.keepsMenu(4, TapAction.NOTHING))
        assertEquals(hold, TapGrid.parse(hold.toString(), needsMenu = false))
        assertEquals(hold, hold.inDirection(true))
        assertEquals(hold, ReaderSettings().with(ReaderSettings(holds = hold).toMap()).holds)
    }

    @Test
    fun menuCanLiveInHoldsOnly() {
        val holdWithMenu = TapGrid.HOLD_DEFAULT.with(4, TapAction.MENU)
        assertTrue(holdWithMenu.hasMenu)
        val tapsNoMenu = (0 until 9).fold(TapGrid.DEFAULT) { grid, cell ->
            assertTrue(grid.keepsMenu(cell, TapAction.NEXT_PAGE, otherHasMenu = holdWithMenu.hasMenu))
            grid.with(cell, TapAction.NEXT_PAGE, requireMenu = !holdWithMenu.hasMenu)
        }
        assertFalse(tapsNoMenu.hasMenu)
        // Once taps has no menu, the last menu in holds cannot be removed.
        assertFalse(holdWithMenu.keepsMenu(4, TapAction.NOTHING, otherHasMenu = tapsNoMenu.hasMenu))
        assertTrue(holdWithMenu.keepsMenu(4, TapAction.MENU, otherHasMenu = tapsNoMenu.hasMenu))
        // Survives serialization and restore when holds has MENU.
        val saved = ReaderSettings(taps = tapsNoMenu, holds = holdWithMenu).toMap()
        val restored = ReaderSettings().with(saved)
        assertEquals(tapsNoMenu, restored.taps)
        assertEquals(holdWithMenu, restored.holds)
        // If holds also loses MENU in a corrupted map, taps gets MENU back at centre.
        val corrupted = saved + ("holds" to TapGrid.HOLD_DEFAULT.toString())
        val recovered = ReaderSettings().with(corrupted)
        assertTrue(recovered.taps.hasMenu)
        assertEquals(TapAction.MENU, recovered.taps.at(0.5f, 0.5f))
    }
}
