package com.jjmluz.photostv

import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationTest {

    private fun back(
        tab: Tab,
        album: Boolean = false,
        person: Boolean = false,
        fromHome: Boolean = false,
        first: Boolean = false,
        rows: Boolean = false,
    ) = backAction(tab, album, person, fromHome, first, rows)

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
}
