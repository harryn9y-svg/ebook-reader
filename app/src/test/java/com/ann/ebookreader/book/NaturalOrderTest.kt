package com.ann.ebookreader.book

import org.junit.Assert.assertEquals
import org.junit.Test

class NaturalOrderTest {

    @Test
    fun numbersSortByValue() {
        val names = listOf("trang 10.jpg", "trang 2.jpg", "Trang 1.jpg", "trang 002b.jpg", "bìa.jpg")
        assertEquals(
            listOf("bìa.jpg", "Trang 1.jpg", "trang 2.jpg", "trang 002b.jpg", "trang 10.jpg"),
            names.sortedWith(NaturalOrder),
        )
    }

    @Test
    fun longNumbersDoNotOverflow() {
        val a = "p99999999999999999999.jpg"
        val b = "p100000000000000000000.jpg"
        assertEquals(listOf(a, b), listOf(b, a).sortedWith(NaturalOrder))
    }
}
