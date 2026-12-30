package com.ann.ebookreader.fonts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FontsTest {

    private val inter = File("src/main/assets/fonts/inter.ttf")

    private fun file(name: String, family: String, weights: IntRange = 400..400, italic: Boolean = false) =
        FontFile(File(name), FontInfo(family, weights, italic, vietnamese = true))

    @Test
    fun readsWhatAFontSaysAboutItself() =
        assertEquals(FontInfo("Inter Variable", 300..700, italic = false, vietnamese = true), FontInfo.read(inter))

    @Test
    fun filesThatAreNoFontsAreRefused() {
        val damaged = File.createTempFile("font", ".ttf")
        try {
            damaged.writeText("không phải font")
            assertNull(FontInfo.read(damaged))
            damaged.writeBytes(inter.readBytes().copyOf(3000))
            assertNull(FontInfo.read(damaged))
            damaged.writeBytes(ByteArray(0))
            assertNull(FontInfo.read(damaged))
        } finally {
            damaged.delete()
        }
    }

    @Test
    fun stylesOfOneFontStayTogether() {
        val families = FontFamilies.group(
            FontFamilies.ADDED,
            listOf(
                file("d", "Lora"),
                file("b", "Be; Vietnam=Pro", 700..700),
                file("c", "Be; Vietnam=Pro", italic = true),
                file("a", "Be; Vietnam=Pro"),
                file("a2", "Be; Vietnam=Pro"),
            ),
        )
        assertEquals(listOf("Be; Vietnam=Pro", "Lora"), families.map { it.name })
        assertEquals("added:Be Vietnam Pro", families[0].id)
        assertEquals(listOf("b", "c", "a"), families[0].files.map { it.file.name })
        assertEquals("a", families[0].regular.file.name)
        assertFalse(families[0].hasWeights)
    }

    @Test
    fun facesNameNoFile() {
        val family = FontFamilies.group(FontFamilies.PHONE, listOf(file("/system/fonts/Roboto.ttf", "Roboto", 100..900))).single()
        assertTrue(family.hasWeights)
        assertTrue("font-weight: 100 900" in family.faces())
        assertTrue("url(/font/${family.css}/0)" in family.faces())
        assertFalse("system" in family.faces())
    }
}
