package com.ann.ebookreader.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SavedRatiosTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun remembersTheRatiosOfTheSameFileOnly() {
        val file = File(folder.root, "ratios")
        assertNull(SavedRatios(file, "10 1").read())
        SavedRatios(file, "10 1").write(listOf(1.5f, 0.7071f))
        assertEquals(listOf(1.5f, 0.7071f), SavedRatios(file, "10 1").read())
        assertNull(SavedRatios(file, "11 1").read())
        file.writeText("10 1\nhỏng")
        assertNull(SavedRatios(file, "10 1").read())
    }

    @Test
    fun largePagesAreDrawnSmallerInTheSameShape() {
        assertEquals(1080 to 1620, PdfPages.size(1080, 1.5f, 12_000_000))
        val (width, height) = PdfPages.size(2160, 3f, 6_000_000)
        assertEquals(3f, height.toFloat() / width, 0.01f)
        assertEquals(6_000_000f, width.toFloat() * height, 20_000f)
    }
}
