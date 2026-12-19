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
    /** Leave the open album for the search that found it. */
    GoSearch,
    /** On Home, move focus from the rows back to the showcase. */
    FocusShowcase,
    /** Leave the app. */
    Exit,
}

/**
 * Home is where the app starts, so Back ends there and only leaves the app from its showcase.
 * A section first closes what is open in it and goes to its first item; something opened from
 * Home ([openedFromHome]) goes straight back there. An album found by a search ([openedFromSearch]) goes
 * back to that search.
 */
fun backAction(
    tab: Tab,
    albumOpen: Boolean,
    personOpen: Boolean,
    openedFromHome: Boolean,
    onFirstItem: Boolean,
    homeFocusInRows: Boolean,
    openedFromSearch: Boolean = false,
): BackAction = when {
    tab == Tab.Home -> if (homeFocusInRows) BackAction.FocusShowcase else BackAction.Exit
    tab == Tab.Albums && albumOpen -> when {
        openedFromHome -> BackAction.GoHome
        openedFromSearch -> BackAction.GoSearch
        else -> BackAction.CloseAlbum
    }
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

/**
 * What Home's showcase is showing: an album, or just a picture when the library has no album to
 * show. A data class, so that the same album again is the same slide and nothing fades.
 */
data class Slide(val key: String, val imageUrl: String?, val album: Album?)

/**
 * The showcase's slide: the album at [index] of [showcase], going round; with no album to show,
 * the [newest] photo, but only once it is known that there are no albums ([albumsSettled]).
 */
fun showcaseSlide(showcase: List<Album>, index: Int, albumsSettled: Boolean, newest: MediaItem?): Slide? = when {
    showcase.isNotEmpty() -> showcase[index.mod(showcase.size)].let { Slide(it.key, it.coverUrl(1920, 1080), it) }
    albumsSettled && newest != null -> Slide(newest.key, newest.fullUrl(1920, 1080), null)
    else -> null
}

/**
 * The cards of Home's "Recent" row. The library's list is a window that a month jump moves into
 * the past: unless it starts at the newest photo ([atTop]), what it holds isn't recent.
 */
fun recentCards(items: List<MediaItem>, atTop: Boolean, limit: Int = 15): List<MediaItem> =
    if (atTop) items.take(limit) else emptyList()

/**
 * Whether Home should fetch another page of albums. Albums come a page at a time, and the first
 * page can hold a single album: Home fetches on until it has [wanted] for its showcase and row, or
 * there are no more. A page that failed isn't asked for again from here.
 */
fun needsMoreAlbums(count: Int, loading: Boolean, endReached: Boolean, failed: Boolean, wanted: Int = 15): Boolean =
    !loading && !endReached && !failed && count < wanted

/** The albums whose title has [query] in it, whatever its case: what a search shows above its photos. */
fun matchingAlbums(albums: List<Album>, query: String, max: Int = 10): List<Album> {
    val words = query.trim()
    if (words.isEmpty()) return emptyList()
    return albums.filter { it.title.contains(words, ignoreCase = true) }.take(max)
}
