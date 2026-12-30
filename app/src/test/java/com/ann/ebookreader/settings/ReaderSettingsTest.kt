package com.ann.ebookreader.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSettingsTest {

    @Test
    fun defaultsOnlyIndentParagraphs() {
        val css = ReaderSettings().css(PageFont.BOOK)
        assertTrue(".ebk-p:not(.ebk-mid) { text-indent: 1.5em !important; }" in css)
        assertFalse("text-align" in css || "margin" in css || "font" in css)
    }

    @Test
    fun everyAlignmentHasAnIndentAndSideMarginsChangeNeither() {
        for (align in TextAlign.entries.filter { it.css != null }) {
            val css = ReaderSettings(align = align).css(PageFont.BOOK)
            assertTrue(align.name, "text-align: ${align.css} !important" in css && "1.5em" in css && ":not" !in css)
            for (sides in ReaderSettings.MARGIN.values) assertEquals(css, ReaderSettings(align = align, marginSides = sides).css(PageFont.BOOK))
        }
        val right = ReaderSettings(align = TextAlign.RIGHT).css(PageFont.BOOK)
        assertTrue("text-indent: 0" in right && "float: right" in right)
    }

    @Test
    fun anIndentOnceLeftToTheBookBecomesTheUsualOne() {
        assertEquals(15, ReaderSettings().with(mapOf("indent" to "-5")).indent)
        assertEquals(0, ReaderSettings().with(mapOf("indent" to "0")).indent)
        assertEquals("one book follows all books", 25, ReaderSettings(indent = 25).with(mapOf("indent" to "-5")).indent)
    }

    @Test
    fun bookFontIsThickenedOthersUseTheirWeights() {
        val book = ReaderSettings(weight = 600)
        assertTrue("-webkit-text-stroke-width: 0.02em" in book.css(PageFont.BOOK))
        assertEquals(400, book.cssWeight(PageFont.BOOK))
        val lora = book.copy(font = "LORA")
        assertFalse("stroke" in lora.css(PageFont.of(ReaderFont.LORA)))
        assertTrue("font-family: Lora" in lora.css(PageFont.of(ReaderFont.LORA)))
        assertEquals(600, lora.cssWeight(PageFont.of(ReaderFont.LORA)))
    }

    @Test
    fun theNightGivesBackThePaperItCameFrom() {
        val sepia = ReaderSettings().withColors(PageColors.SEPIA)
        val night = sepia.toggleNight()
        assertEquals(PageColors.DARK, night.colors)
        assertEquals("on and off changes nothing", sepia, night.toggleNight())
        assertEquals("also after the book was closed", sepia, ReaderSettings().with(night.toMap()).toggleNight())
        assertEquals("one book in the dark", mapOf("colors" to "DARK"), night.differences(sepia))
        assertEquals("from versions without it", PageColors.SEPIA, ReaderSettings().with(mapOf("colors" to "SEPIA")).day)
        assertEquals(PageColors.LIGHT, ReaderSettings().with(mapOf("colors" to "DARK")).toggleNight().colors)
    }

    @Test
    fun theNightIsTheDarkPaperChosenLast() {
        val blue = ReaderSettings().withColors(PageColors.GREEN).withColors(PageColors.BLUE)
        assertEquals(PageColors.GREEN, blue.toggleNight().colors)
        assertEquals(PageColors.BLUE, blue.toggleNight().toggleNight().colors)
        assertEquals(blue.toggleNight(), ReaderSettings().with(blue.toggleNight().toMap()))
    }

    @Test
    fun theLookIsApartFromThePaper() {
        val fresh = ReaderSettings.of(emptyMap())
        assertEquals(AppLook.WOOD to false, fresh.look to fresh.isAppDark)
        assertTrue("the lamp is for the night", fresh.copy(look = AppLook.LAMP).isAppDark)
        assertFalse("unless the day is chosen", fresh.copy(look = AppLook.LAMP, appDark = false).isAppDark)
        assertEquals(PageColors.SEPIA, fresh.withColors(PageColors.SEPIA).copy(look = AppLook.SOFT).colors)
        for (look in AppLook.entries) for (dark in listOf(null, true, false)) {
            val settings = ReaderSettings(look = look, appDark = dark)
            assertEquals(settings, ReaderSettings.of(settings.toMap()))
        }
        assertEquals("a look of a later version", AppLook.WOOD, ReaderSettings.of(mapOf("look" to "?")).look)
    }

    @Test
    fun anAppThatWasDarkStaysDark() {
        assertTrue(ReaderSettings.of(mapOf("colors" to "DARK")).isAppDark)
        assertFalse(ReaderSettings.of(mapOf("colors" to "SEPIA")).isAppDark)
        assertFalse("only the page is dark", ReaderSettings.of(ReaderSettings(colors = PageColors.DARK).toMap()).isAppDark)
        assertEquals("one book in the dark says nothing about the app", null, ReaderSettings().with(mapOf("colors" to "DARK")).appDark)
    }

    @Test
    fun theFirstPapersKeepTheirNumbers() = assertEquals(listOf(PageColors.LIGHT, PageColors.SEPIA, PageColors.DARK), PageColors.entries.take(3))

    @Test
    fun gapsBecomeStyles() {
        assertTrue("margin-bottom: 0.5em" in ReaderSettings(paragraphGap = 50).css(PageFont.BOOK))
        assertTrue("margin-bottom: 0.0em" in ReaderSettings(paragraphGap = 0).css(PageFont.BOOK))
        assertTrue("word-spacing: 0.05em" in ReaderSettings(wordGap = 5).css(PageFont.BOOK))
        assertTrue("text-indent: 1.5em" in ReaderSettings(indent = 15).css(PageFont.BOOK))
        assertTrue("text-align: justify" in ReaderSettings(align = TextAlign.JUSTIFY).css(PageFont.BOOK))
        assertTrue("letter-spacing: -0.03em" in ReaderSettings(letterGap = -3).css(PageFont.BOOK))
    }

    @Test
    fun slidersReachEveryStepAndBothEnds() {
        for (scale in listOf(ReaderSettings.GAP, ReaderSettings.MARGIN, ReaderSettings.PARAGRAPH_GAP, ReaderSettings.INDENT, ReaderSettings.WEIGHT)) {
            for (value in scale.range step scale.step) assertEquals(value, scale.at(scale.along(value)))
            assertEquals(scale.range.first, scale.at(-1f))
            assertEquals(scale.range.last, scale.at(2f))
        }
    }

    @Test
    fun valuesSurviveBeingSaved() {
        val all = ReaderSettings(
            "LORA", 21, 500, -3, 4, TextAlign.RIGHT, 180, 50, 20, 8, 12, 16, PageColors.DARK, PageColors.SEPIA, 8, 120, true, true, PageFlip.SLOW, PageFlip.OFF, PageRatio.R9_16, true, true,
            TapGrid.DEFAULT.with(0, TapAction.FULL_SCREEN), TapGrid.HOLD_DEFAULT.with(8, TapAction.BOOKMARK), false, true,
        )
        assertEquals(all, ReaderSettings().with(all.toMap()))
        assertEquals(ReaderSettings(fontSize = 40), ReaderSettings().with(mapOf("fontSize" to "999", "font" to "?", "rate" to "x")))
    }

    @Test
    fun speedGoesFrom70To130PercentInStepsOf5() {
        assertEquals(listOf(70, 75, 80, 85, 90, 95, 100, 105, 110, 115, 120, 125, 130), ReaderSettings.RATE.values.toList())
        ReaderSettings.RATE.values.forEach { assertEquals(it, ReaderSettings().with(ReaderSettings(rate = it).toMap()).rate) }
    }

    @Test
    fun anOldSpeedBecomesTheNearestStep() {
        fun rate(saved: String) = ReaderSettings().with(mapOf("rate" to saved)).rate
        assertEquals(listOf(75, 100, 125, 130, 130), listOf("0.75", "1.0", "1.25", "1.5", "2.0").map(::rate))
        assertEquals(listOf(70, 85, 130, 100, 100, 100), listOf("10", "83", "400", "0", "-1", "NaN").map(::rate))
    }

    @Test
    fun valuesFromBeforeTheScalesChangedAreKeptAsNearAsPossible() {
        fun sides(vararg old: Pair<String, String>) = ReaderSettings().with(mapOf(*old)).marginSides
        assertEquals(40, sides("marginLeft" to "20", "marginRight" to "60"))
        assertEquals(24, sides("marginLeft" to "20", "marginRight" to "24"))
        assertEquals("the other side was as for all books", 32, sides("marginLeft" to "40"))
        assertEquals("the new value wins", 8, sides("marginLeft" to "40", "marginRight" to "40", "marginSides" to "8"))
        val gaps = ReaderSettings().with(mapOf("letterGap" to "20", "wordGap" to "60"))
        assertEquals(5 to 5, gaps.letterGap to gaps.wordGap)
    }

    @Test
    fun fontsOfEveryKindAreRemembered() {
        // The first versions knew nothing but the names of the bundled fonts.
        assertEquals("NUNITO", ReaderSettings().with(mapOf("font" to "NUNITO")).font)
        for (id in listOf("phone:Noto Serif", "added:Be Vietnam Pro")) assertEquals(id, ReaderSettings().with(mapOf("font" to id)).font)
        assertEquals("BOOK", ReaderSettings().with(mapOf("font" to "Arial")).font)
    }

    @Test
    fun bookOnlyOverridesWhatWasChangedInIt() {
        val before = ReaderSettings(fontSize = 20)
        val own = before.copy(marginSides = 40).differences(before)
        assertEquals(mapOf("marginSides" to "40"), own)
        // A later change for all books still reaches this one.
        assertEquals(ReaderSettings(fontSize = 26, marginSides = 40), ReaderSettings(fontSize = 26).with(own))
    }
}
