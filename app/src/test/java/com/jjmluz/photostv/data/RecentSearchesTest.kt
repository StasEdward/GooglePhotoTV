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

    @Test
    fun `a new search is saved where the list was read from, whoever signed in since`() {
        var first = listOf("sea")
        var second = listOf("dog")
        val history = SearchHistory(first) { first = it }
        // Another account takes over; the page on screen still shows the first one's library.
        SearchHistory(second) { second = it }

        assertEquals(listOf("cat", "sea"), history.add("cat"))

        assertEquals(listOf("cat", "sea"), first)
        assertEquals(listOf("dog"), second)
        assertEquals(listOf("cat", "sea"), history.recent)
    }

    @Test
    fun `clearing forgets the searches, and saves that`() {
        var saved = listOf("sea", "dog")
        val history = SearchHistory(saved) { saved = it }

        history.clear()

        assertEquals(emptyList<String>(), history.recent)
        assertEquals(emptyList<String>(), saved)
    }

    @Test
    fun `the search on screen is not offered again among the recent ones`() {
        assertEquals(listOf("dog"), otherSearches(listOf("Sea", "dog"), "sea"))
        assertEquals(listOf("sea", "dog"), otherSearches(listOf("sea", "dog"), ""))
    }

    @Test
    fun `a search of spaces saves nothing`() {
        var saves = 0
        val history = SearchHistory(listOf("sea")) { saves++ }

        assertEquals(listOf("sea"), history.add("  "))
        assertEquals(0, saves)
    }
}
