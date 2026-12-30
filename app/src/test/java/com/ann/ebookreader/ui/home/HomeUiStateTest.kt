package com.ann.ebookreader.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeUiStateTest {

    @Test
    fun aScanThatWasStoppedDoesNotStartAgainByItsLastBook() {
        assertEquals(5, HomeUiState(scanning = 0).found(5).scanning)
        assertNull(HomeUiState(scanning = null).found(5).scanning)
    }
}
