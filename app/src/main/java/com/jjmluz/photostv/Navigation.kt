package com.jjmluz.photostv

import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.MediaItem

/** What the Back key does on the main screen. */
enum class BackAction {
    /** Leave the open album for the list of albums. */
    CloseAlbum,
    /** Leave the open person for the list of people. */
    ClosePerson,
    /** Move focus to the first item of the list on screen. */
    FocusFirstItem,
    /** Go to Home: to where an album, person or photo was opened from, else to the showcase. */
    GoHome,
    /** On Home, move focus from the rows back to the showcase. */
    FocusShowcase,
    /** Leave the app. */
    Exit,
}

/**
 * Home is where the app starts, so Back ends there and only leaves the app from its showcase.
 * A section first closes what is open in it and goes to its first item; something opened from
 * Home ([openedFromHome]) goes straight back there.
 */
fun backAction(
    tab: Tab,
    albumOpen: Boolean,
    personOpen: Boolean,
    openedFromHome: Boolean,
    onFirstItem: Boolean,
    homeFocusInRows: Boolean,
): BackAction = when {
    tab == Tab.Home -> if (homeFocusInRows) BackAction.FocusShowcase else BackAction.Exit
    tab == Tab.Albums && albumOpen -> if (openedFromHome) BackAction.GoHome else BackAction.CloseAlbum
    tab == Tab.People && personOpen -> if (openedFromHome) BackAction.GoHome else BackAction.ClosePerson
    onFirstItem -> BackAction.GoHome
    else -> BackAction.FocusFirstItem
}

/** How many albums Home's showcase goes through. */
private const val SHOWCASE_ALBUMS = 8

/** The albums Home's showcase shows in turn: the first few that have a cover to fill the screen with. */
fun showcaseAlbums(albums: List<Album>): List<Album> = albums.filter { it.coverUrl != null }.take(SHOWCASE_ALBUMS)

/** Where a slideshow asked to start at [from] really starts: the first photo from there on, if any. */
fun firstPhotoIndex(items: List<MediaItem>, from: Int): Int? =
    (from.coerceAtLeast(0) until items.size).firstOrNull { !items[it].isVideo }

/** Names of Home's elements, for returning focus to them: the showcase's buttons start with [HERO_PREFIX]. */
const val HERO_PREFIX = "hero-"
const val HERO_PLAY = "hero-play"
const val HERO_OPEN = "hero-open"
