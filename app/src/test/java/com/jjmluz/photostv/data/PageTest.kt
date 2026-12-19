package com.jjmluz.photostv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PageTest {

    @Test
    fun `an empty page is the end of the list, whatever it says comes next`() {
        assertEquals(Page(emptyList<Int>(), null), Page(emptyList<Int>(), "more").endIfEmpty())
    }

    @Test
    fun `a page with items keeps what comes next`() {
        assertEquals(Page(listOf(1), "more"), Page(listOf(1), "more").endIfEmpty())
    }
}
