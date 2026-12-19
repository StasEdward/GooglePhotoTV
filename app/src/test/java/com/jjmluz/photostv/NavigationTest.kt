package com.jjmluz.photostv

import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {

    private fun back(
        tab: Tab,
        album: Boolean = false,
        person: Boolean = false,
        fromHome: Boolean = false,
        first: Boolean = false,
        rows: Boolean = false,
        fromSearch: Boolean = false,
    ) = backAction(tab, album, person, fromHome, first, rows, openedFromSearch = fromSearch)

    @Test
    fun `home exits from the showcase and returns to it from the rows`() {
        assertEquals(BackAction.Exit, back(Tab.Home))
        assertEquals(BackAction.FocusShowcase, back(Tab.Home, rows = true))
    }

    @Test
    fun `a section goes to its first item, then home`() {
        for (tab in listOf(Tab.Photos, Tab.Albums, Tab.Favorites, Tab.People)) {
            assertEquals(BackAction.FocusFirstItem, back(tab))
            assertEquals(BackAction.GoHome, back(tab, first = true))
        }
    }

    @Test
    fun `an open album or person closes, or returns home when opened from there`() {
        assertEquals(BackAction.CloseAlbum, back(Tab.Albums, album = true))
        assertEquals(BackAction.GoHome, back(Tab.Albums, album = true, fromHome = true))
        assertEquals(BackAction.ClosePerson, back(Tab.People, person = true))
        assertEquals(BackAction.GoHome, back(Tab.People, person = true, fromHome = true))
    }

    @Test
    fun `an album open in another section does not affect back`() {
        assertEquals(BackAction.FocusFirstItem, back(Tab.Photos, album = true))
    }

    @Test
    fun `the showcase takes the first eight albums that have a cover`() {
        val albums = (1..12).map { Album("a$it", "t", if (it % 3 == 0) null else "u$it", 1, null) }
        assertEquals(listOf("a1", "a2", "a4", "a5", "a7", "a8", "a10", "a11"), showcaseAlbums(albums).map { it.key })
    }

    @Test
    fun `a slideshow starts on the first photo at or after the start`() {
        fun item(k: String, video: Boolean) = MediaItem(k, "u", 1, 1, 0, 0, if (video) 1000L else null)
        val items = listOf(item("v1", true), item("p1", false), item("v2", true))
        assertEquals(1, firstPhotoIndex(items, 0))
        assertNull(firstPhotoIndex(items, 2))
        assertNull(firstPhotoIndex(emptyList(), 0))
    }

    @Test
    fun `the same album gives an equal slide, so the showcase does not fade to itself`() {
        val albums = listOf(Album("a", "t", "u", 1, null))
        assertEquals(showcaseSlide(albums, 0, albumsSettled = true, newest = null), showcaseSlide(albums, 0, albumsSettled = true, newest = null))
        assertEquals("a", showcaseSlide(albums, 5, albumsSettled = true, newest = null)?.key)
    }

    @Test
    fun `without albums the showcase is the newest photo, once albums are known to be none`() {
        val photo = MediaItem("p", "u", 1, 1, 0, 0, null)
        assertNull(showcaseSlide(emptyList(), 0, albumsSettled = false, newest = photo))
        val slide = showcaseSlide(emptyList(), 0, albumsSettled = true, newest = photo)
        assertEquals("p", slide?.key)
        assertNull(slide?.album)
        assertNull(showcaseSlide(emptyList(), 0, albumsSettled = true, newest = null))
    }

    @Test
    fun `recent is empty unless the library is showing from its newest photo`() {
        val items = (1..20).map { MediaItem("p$it", "u", 1, 1, 0, 0, null) }
        assertEquals(15, recentCards(items, atTop = true).size)
        assertEquals(emptyList<MediaItem>(), recentCards(items, atTop = false))
    }

    @Test
    fun `home asks for more albums until it has enough, the list ends, or it fails`() {
        assertTrue(needsMoreAlbums(count = 1, loading = false, endReached = false, failed = false))
        assertFalse(needsMoreAlbums(count = 15, loading = false, endReached = false, failed = false))
        assertFalse(needsMoreAlbums(count = 1, loading = true, endReached = false, failed = false))
        assertFalse(needsMoreAlbums(count = 1, loading = false, endReached = true, failed = false))
        assertFalse(needsMoreAlbums(count = 1, loading = false, endReached = false, failed = true))
    }

    @Test
    fun `albums are matched by a part of their title, whatever its case`() {
        val albums = listOf(Album("a", "Кипр 04.2023", null, 1, null), Album("b", "Wedding", null, 1, null), Album("c", "кипр и море", null, 1, null))
        assertEquals(listOf("a", "c"), matchingAlbums(albums, "КИПР").map { it.key })
        assertEquals(emptyList<Album>(), matchingAlbums(albums, "  "))
        assertEquals(1, matchingAlbums(albums, "кипр", max = 1).size)
    }

    @Test
    fun `the search section goes to its first result, then home`() {
        assertEquals(BackAction.FocusFirstItem, back(Tab.Search))
        assertEquals(BackAction.GoHome, back(Tab.Search, first = true))
    }

    @Test
    fun `an album found by a search goes back to the search`() {
        assertEquals(BackAction.GoSearch, back(Tab.Albums, album = true, fromSearch = true))
        assertEquals(BackAction.CloseAlbum, back(Tab.Albums, album = true))
    }
}
