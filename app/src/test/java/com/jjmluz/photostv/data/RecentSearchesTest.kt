package com.jjmluz.photostv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchesTest {

    @Test
    fun `the newest search comes first`() {
        assertEquals(listOf("sea", "dog"), addRecent(listOf("dog"), "sea"))
    }

    @Test
    fun `a repeated search moves to the front, whatever its case`() {
        assertEquals(listOf("Sea", "dog"), addRecent(listOf("dog", "sea"), "Sea"))
    }

    @Test
    fun `only the last eight are kept`() {
        assertEquals(listOf("new") + (1..7).map { "q$it" }, addRecent((1..8).map { "q$it" }, "new"))
    }

    @Test
    fun `a search of spaces is not kept, and a search is kept trimmed`() {
        assertEquals(listOf("dog"), addRecent(listOf("dog"), "   "))
        assertEquals(listOf("sea", "dog"), addRecent(listOf("dog"), "  sea "))
    }

    @Test
    fun `a search that spans lines is kept as one line`() {
        assertEquals(listOf("sea and sky"), addRecent(emptyList(), "sea\nand sky"))
    }
}
