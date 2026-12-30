package com.ann.ebookreader.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.settings.PageColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentsTest {

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun check(name: String, ink: Color, paper: Color, least: Float = 4.5f) {
        val found = contrast(ink, paper)
        assertTrue("$name: $found", found >= least)
    }

    @Test
    fun wordsCanBeReadInEveryLook() {
        for (look in AppLook.entries) for (dark in listOf(false, true)) {
            val colors = Accents.of(look, dark)
            val name = "$look $dark"
            assertEquals(look to dark, colors.look to colors.dark)
            for (paper in listOf(colors.paper, colors.panel, colors.edge)) check("$name ink", colors.ink, paper)
            for (paper in listOf(colors.paper, colors.panel)) {
                check("$name muted", colors.muted, paper)
                check("$name warning", colors.warning, paper)
                check("$name main", colors.main, paper)
            }
            check("$name on main", colors.onMain, colors.main)
            for (words in listOf(colors.onBlock, colors.onBlockMuted)) for (paper in listOf(colors.block, colors.field)) check("$name block", words, paper)
            check("$name spark", colors.spark, colors.block, 3f)
            check("$name go on", colors.onGoOn, colors.goOn)
            check("$name go on spark", colors.goOnSpark, colors.goOn, 3f)
            for (label in listOf(colors.readingLabel, colors.finishedLabel, colors.unreadLabel)) check("$name label", label.ink, label.paper)
            if (look != AppLook.LAMP) for (count in listOf(colors.reading, colors.finished, colors.all)) check("$name count", colors.onCount, count)
        }
    }

    @Test
    fun everyPaperIsEasyToReadOn() {
        fun color(hex: String) = Color(0xFF000000 or hex.drop(1).toLong(16))
        assertEquals(PageColors.entries.toSet(), PageColors.SHOWN.toSet())
        for (paper in PageColors.entries) {
            check("$paper", color(paper.text), color(paper.background), 7f)
            check("$paper muted", color(paper.muted), color(paper.background))
            check("$paper link", color(paper.link), color(paper.background))
            assertEquals("$paper", paper.dark, color(paper.background).luminance() < 0.2f)
        }
    }
}
