package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageSizeTest {

    private fun bytes(hex: String) = hex.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun size(hex: String) = ImageSize.read(bytes(hex).inputStream())?.let { it.width to it.height }

    @Test
    fun png() = assertEquals(800 to 600, size("89504E470D0A1A0A 0000000D 49484452 00000320 00000258"))

    @Test
    fun gif() = assertEquals(320 to 200, size("474946383961 4001 C800"))

    @Test
    fun jpegSkipsOtherSegments() =
        assertEquals(1600 to 1000, size("FFD8 FFE0 0004 0000 FFDB 0003 00 FFC2 0011 08 03E8 0640 03"))

    @Test
    fun rotatedPhotoSwapsSides() = assertEquals(
        1000 to 1600,
        size("FFD8 FFE1 0022 457869660000 4D4D002A00000008 0001 0112 0003 00000001 0006 0000 00000000 FFC0 0011 08 03E8 0640 03"),
    )

    @Test
    fun webpExtended() =
        assertEquals(1024 to 512, size("52494646 00000000 57454250 56503858 0A000000 00000000 FF0300 FF0100"))

    @Test
    fun damagedOrUnknown() {
        assertNull(size("FFD8 FFE0"))
        assertNull(size("00010203"))
        assertNull(size(""))
    }
}
