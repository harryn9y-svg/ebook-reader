package com.ann.ebookreader.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class CropsTest {

    private val pages = List(40) { 1.5f }

    private fun crop(left: Float, top: Float, right: Float, bottom: Float) = Crop(left, top, right, bottom)

    private fun same(expected: Crop, actual: Crop, within: Float = 0.0001f) =
        listOf(Crop::left, Crop::top, Crop::right, Crop::bottom).forEach { assertEquals("$expected and $actual", it(expected), it(actual), within) }

    /** A page 300 wide and 450 high, on [paper] with some [noise]: something dark from 30, 45 to 270, 405. */
    private fun page(paper: Int = 255, noise: Int = 0, more: (IntArray) -> Unit = {}): IntArray {
        val random = Random(7)
        val light = IntArray(300 * 450) { (paper + if (noise == 0) 0 else random.nextInt(2 * noise) - noise).coerceIn(0, 255) }
        for (y in 45 until 405) for (x in 30 until 270) light[y * 300 + x] = 20
        return light.also(more)
    }

    private fun find(light: IntArray) = Margins.find(light, 300, 450)

    private val found = crop(0.1f, 0.1f, 0.1f, 0.1f)

    @Test
    fun findsMarginsOnAnyLightPaper() {
        same(found, find(page()))
        same(found, find(page(paper = 235, noise = 12)))
        same(found, find(page(paper = 200, noise = 15)))
        same(found, find(page(paper = 180, noise = 8)))
        assertEquals("a dark page", Crop.NONE, find(IntArray(300 * 450) { 30 }))
        assertEquals(Margins.EMPTY, find(IntArray(300 * 450) { 240 }))
    }

    @Test
    fun specksAndTheRimOfAScanAreNoPicture() {
        same(found, find(page(paper = 240) { it[20 * 300 + 10] = 0; it[430 * 300 + 150] = 0 }))
        same(found, find(page { for (y in 0 until 450) for (x in 0..2) it[y * 300 + x] = 40 }))
    }

    @Test
    fun whatIsPrintedInTheMarginStays() {
        // A page number, and one thin line at the left.
        same(crop(0.1f, 0.1f, 0.1f, 20 / 450f), find(page { for (y in 424 until 430) for (x in 147 until 153) it[y * 300 + x] = 60 }))
        same(crop(0.05f, 0.1f, 0.1f, 0.1f), find(page { for (y in 45 until 405) it[y * 300 + 15] = 90 }))
    }

    @Test
    fun aPictureUpToOneEdgeLeavesTheOthers() {
        same(crop(0f, 0.1f, 0.1f, 0.1f), find(page { for (y in 45 until 405) for (x in 0 until 30) it[y * 300 + x] = 20 }))
        same(crop(0f, 0f, 0.1f, 0.1f), find(page { for (y in 0 until 405) for (x in 0 until 270) it[y * 300 + x] = 20 }))
    }

    @Test
    fun everyPageOfAComicIsCutByItself() {
        val margins = List(40) { if (it % 2 == 0) Crop.NONE else found }.toMutableList<Crop?>()
        margins[3] = null
        margins[5] = Margins.EMPTY
        margins[7] = crop(0.5f, 0.015f, 0f, 0.1f)
        val crops = Crops.of(margins, pages, text = false)
        same(crop(0.092f, 0.092f, 0.092f, 0.092f), crops[1])
        for (whole in listOf(0, 2, 3, 5)) assertEquals(Crop.NONE, crops[whole])
        same(crop(0.25f, 0f, 0f, 0.092f), crops[7])
        assertEquals(1.5f * 0.816f / 0.816f, crops[1].ratio(1.5f), 0.0001f)
    }

    @Test
    fun pagesOfTextKeepTheSizeOfTheirLetters() {
        val even = crop(0.168f, 0.068f, 0.068f, 0.068f)
        val odd = crop(0.068f, 0.068f, 0.118f, 0.068f)
        val margins = List(40) { if (it % 2 == 0) even else odd }.toMutableList<Crop?>()
        // The end of a chapter, and a picture that needs more room.
        margins[11] = crop(0.068f, 0.068f, 0.3f, 0.7f)
        margins[12] = crop(0.02f, 0.068f, 0.068f, 0.068f)
        val crops = Crops.of(margins, pages, text = true)
        same(crop(0.06f, 0.06f, 0.11f, 0.06f), crops[1])
        same(crops[1], crops[11])
        assertEquals(crops[1].width, crops[2].width, 0.0001f)
        same(crop(0.012f, 0.06f, crops[2].right, 0.06f), crops[12])
        margins[Crops.samples(40)[0]] = null
        assertTrue("not known yet", Crops.of(margins, pages, text = true).all { it == Crop.NONE })
    }

    @Test
    fun scannedPicturesInAPdfAreCutOneByOne() {
        val margins = List(40) { if (it % 4 < 2) found else Crop.NONE }
        val crops = Crops.of(margins, pages, text = true)
        same(crop(0.092f, 0.092f, 0.092f, 0.092f), crops[1])
        assertEquals(Crop.NONE, crops[2])
    }

    @Test
    fun aStripKeepsItsPauses() {
        val crops = Crops.of(List(40) { found }, List(40) { 5f }, text = false)
        same(crop(0.092f, 0f, 0.092f, 0f), crops[1])
        assertTrue(Crops.of(List(40) { if (it < 20) found else Crop.NONE }, List(40) { 5f }, false).all { it == Crop.NONE })
    }

    @Test
    fun looksAtPagesOfBothSides() {
        val samples = Crops.samples(40)
        assertEquals(5, samples.count { it % 2 == 0 })
        assertEquals(10, samples.size)
        assertEquals(listOf(0, 1, 2), Crops.samples(3))
        assertEquals(emptyList<Int>(), Crops.samples(0))
        assertEquals(emptyList<Crop>(), Crops.of(emptyList(), emptyList(), text = true))
    }

    @Test
    fun aPictureOfTheWholePageServesUntilTheOneWithoutMarginsIsThere() {
        val crop = crop(0.1f, 0.2f, 0.3f, 0f)
        same(crop, crop.within(Crop.NONE)!!)
        same(Crop.NONE, crop.within(crop)!!)
        same(crop(0f, 0.25f, 0f, 0f), crop(0.5f, 0.4f, 0f, 0f).within(crop(0.5f, 0.2f, 0f, 0f))!!)
        assertEquals("the margins are not in it", null, Crop.NONE.within(crop))
    }
}
