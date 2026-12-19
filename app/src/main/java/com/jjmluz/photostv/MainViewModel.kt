package com.jjmluz.photostv

import android.app.Application
import android.util.Log
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.DayMemory
import com.jjmluz.photostv.data.Feed
import com.jjmluz.photostv.data.MediaItem
import com.jjmluz.photostv.data.MonthIndex
import com.jjmluz.photostv.data.NotSignedInException
import com.jjmluz.photostv.data.OnThisDay
import com.jjmluz.photostv.data.Page
import com.jjmluz.photostv.data.Person
import com.jjmluz.photostv.data.Profile
import com.jjmluz.photostv.data.RecentSearches
import com.jjmluz.photostv.data.SearchHistory
import com.jjmluz.photostv.data.addRecent
import com.jjmluz.photostv.data.endOnRefusal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

private const val TAG = "PhotosTV"

enum class Tab { Home, Photos, Albums, Favorites, People, Search }

sealed interface AuthState {
    data object Checking : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val account: String?) : AuthState
    data class Failed(val error: Throwable) : AuthState
}

/** A grid of media with its own scroll position, so it survives navigating away and back. */
class MediaGrid(val feed: Feed<MediaItem>) {
    val gridState = LazyGridState()
    /** Item to move focus to the next time the grid is shown. */
    var restoreKey by mutableStateOf<String?>(null)
    /** Item that has focus right now, if any. */
    var focusedKey: String? = null
}

class AlbumPage(val album: Album, val grid: MediaGrid) {
    var focusedOnce = false
}

class PersonPage(val person: Person, val grid: MediaGrid) {
    var focusedOnce = false
}

/** [slideshow]: start playing at once. [homeKey]: the Home element it was opened from, if it was. */
class Viewer(val grid: MediaGrid, val startIndex: Int, val slideshow: Boolean = false, val homeKey: String? = null)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PhotosTvApp
    private val api = app.api

    var auth by mutableStateOf<AuthState>(AuthState.Checking)
        private set

    /** The signed-in account, for the avatar; just the email until its name and picture arrive. */
    var profile by mutableStateOf<Profile?>(null)
        private set

    /** The other accounts signed in on this TV, which the account menu can switch to. */
    var otherAccounts by mutableStateOf<List<Profile>>(emptyList())
        private set

    /** Whether the sign-in screen is showing to add an account, over the current one. */
    var addingAccount by mutableStateOf(false)
        private set

    /** Whether the account button takes focus when the library shows again, after adding was cancelled. */
    var refocusAccount = false

    private var connecting: Job? = null

    var tab by mutableStateOf(Tab.Home)
        private set

    /** The Home element to give focus to when Home next shows; Home clears it once it has. */
    var homeRestoreKey by mutableStateOf<String?>(HERO_PLAY)

    /** The Home element that has focus right now, if any. */
    var homeFocusedKey: String? = null

    /** Which of the showcase's albums is showing; kept here so it survives the viewer. */
    var showcaseIndex by mutableIntStateOf(0)

    /** The Home element the open album or person was opened from; null when it wasn't opened from Home. */
    private var homeOrigin: String? = null

    /** Whether Home is scrolled down to its rows, which then pass under an opaque top bar. */
    var homeScrolled by mutableStateOf(false)

    /** Today's date in earlier years, for Home's first row. */
    val onThisDay = OnThisDay(api, viewModelScope)

    val photos = MediaGrid(
        Feed(viewModelScope, MediaItem::key, api::timeline, seek = { api.timelineAt(it) }, timeOf = MediaItem::timestamp),
    )

    /** Months with photos, for the timeline panel on the Fotos page. */
    val months = MonthIndex(application, api, viewModelScope)

    val albums = Feed(viewModelScope, Album::key, api::albums)
    val albumsGridState = LazyGridState()
    var albumsRestoreKey by mutableStateOf<String?>(null)
    var albumsFocusedKey: String? = null

    var openAlbum by mutableStateOf<AlbumPage?>(null)
        private set

    val favorites = MediaGrid(Feed(viewModelScope, MediaItem::key, fetch = { endOnRefusal(it, api::favorites) }))

    val people = Feed(viewModelScope, Person::key, fetch = api::people)
    val peopleGridState = LazyGridState()
    var peopleRestoreKey by mutableStateOf<String?>(null)
    var peopleFocusedKey: String? = null

    var openPerson by mutableStateOf<PersonPage?>(null)
        private set

    var viewer by mutableStateOf<Viewer?>(null)
        private set

    /** The words last searched for, and what was found; no results before the first search. */
    var searchQuery by mutableStateOf("")
        private set
    var searchResults by mutableStateOf<MediaGrid?>(null)
        private set

    /** The searches made on this TV for the current account, newest first. */
    var recentSearches by mutableStateOf(emptyList<String>())

    /** The album a search found and opened: where focus goes when Back returns to that search. */
    var searchRestoreKey by mutableStateOf<String?>(null)

    /** The open album was found by the search on the Search page; Back returns there. */
    private var fromSearch = false

    /** Where [recentSearches] were read from and are saved to: the account connected to, not whichever is current. */
    private var history: SearchHistory? = null
        private set

    private val locations = mutableMapOf<String, String?>()

    init {
        connect()
        // Signing in from the phone opens that account's library without any action on the TV. The
        // TV's web session is already the new account's, whatever was showing before.
        viewModelScope.launch {
            app.pairing.signedIn.collect {
                addingAccount = false
                resetLibrary()
                api.reset()
                connect()
            }
        }
    }

    fun connect() {
        auth = AuthState.Checking
        connecting?.cancel()
        connecting = viewModelScope.launch {
            auth = try {
                AuthState.SignedIn(api.connect()).also {
                    loadProfile(it.account)
                    val store = RecentSearches(app, app.account.email)
                    history = SearchHistory(store.list) { store.list = it }.also { recentSearches = it.recent }
                    photos.feed.refresh()
                    albums.refresh()
                    favorites.feed.refresh()
                    people.refresh()
                    months.refresh(app.account.email ?: it.account)
                }
            } catch (e: NotSignedInException) {
                Log.i(TAG, "connect: not signed in")
                // No account is current, but accounts signed in from the phone are still here.
                val saved = app.account.emails.firstOrNull()
                if (app.account.email == null && saved != null) {
                    switchAccount(saved)
                    return@launch
                }
                AuthState.SignedOut
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "connect failed", e)
                AuthState.Failed(e)
            }
        }
    }

    private fun loadProfile(email: String?) {
        val account = app.account
        profile = account.savedProfile() ?: Profile(null, email, null)
        otherAccounts = account.emails.filter { it != account.email }.mapNotNull(account::savedProfile)
        viewModelScope.launch {
            runCatching { account.profile() }
                .onSuccess { if (it != null) profile = it }
                .onFailure { Log.w(TAG, "Profile failed", it) }
        }
    }

    /** Signs the current account out; the next saved account, if any, takes its place. */
    fun signOut() {
        viewModelScope.launch {
            months.clear()
            app.signOut()
            resetLibrary()
            val next = app.account.emails.firstOrNull()
            if (next != null) switchAccount(next) else auth = AuthState.SignedOut
        }
    }

    /** Shows the library of [email], one of [otherAccounts], from a web session of its own. */
    fun switchAccount(email: String) {
        auth = AuthState.Checking
        resetLibrary()
        connecting?.cancel()
        connecting = viewModelScope.launch {
            try {
                app.account.switchTo(email)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "switch to $email failed", e)
                auth = AuthState.Failed(e)
                return@launch
            }
            api.reset()
            connect()
        }
    }

    /** Shows the sign-in screen, so the phone can add another account; Back returns to this one. */
    fun addAccount() {
        addingAccount = true
    }

    fun cancelAddAccount() {
        refocusAccount = true
        addingAccount = false
    }

    /** Forgets what was on screen for the previous account. */
    private fun resetLibrary() {
        profile = null
        otherAccounts = emptyList()
        openAlbum = null
        openPerson = null
        viewer = null
        tab = Tab.Home
        homeRestoreKey = HERO_PLAY
        homeFocusedKey = null
        homeOrigin = null
        homeScrolled = false
        searchQuery = ""
        searchResults = null
        recentSearches = emptyList()
        history = null
        fromSearch = false
        searchRestoreKey = null
        showcaseIndex = 0
        onThisDay.clear()
        locations.clear()
        photos.restoreKey = null
        photos.focusedKey = null
        albumsRestoreKey = null
        albumsFocusedKey = null
        favorites.restoreKey = null
        favorites.focusedKey = null
        peopleRestoreKey = null
        peopleFocusedKey = null
    }

    /** Reloads the library from the top, so photos added since it loaded show up. */
    fun refresh() {
        if (auth !is AuthState.SignedIn) return
        photos.restoreKey = null
        photos.feed.refresh()
        albums.refresh()
        favorites.restoreKey = null
        favorites.feed.refresh()
        people.refresh()
        openAlbum?.grid?.feed?.refresh()
        openPerson?.grid?.feed?.refresh()
        months.refresh(app.account.email ?: (auth as AuthState.SignedIn).account)
    }

    fun select(target: Tab) {
        // Re-selecting Albums while inside an album goes back to the album list.
        if (target == Tab.Albums && tab == Tab.Albums) openAlbum = null
        if (target == Tab.People && tab == Tab.People) openPerson = null
        // Choosing a section by hand ends the trip that started on Home.
        homeOrigin = null
        fromSearch = false
        tab = target
    }

    /** Looks for [query] in the library and remembers it among the recent searches; a blank one does nothing. */
    fun search(query: String) {
        val words = query.replace(Regex("\\s+"), " ").trim()
        if (words.isEmpty()) return
        searchQuery = words
        searchRestoreKey = null
        searchResults = MediaGrid(Feed(viewModelScope, MediaItem::key, fetch = { page -> endOnRefusal(page) { api.search(words, it) } }))
            .also { it.feed.loadMore() }
        recentSearches = history?.add(words) ?: addRecent(recentSearches, words)
    }

    /** Ends the search: no words, no results, the page as it was before the first one. */
    fun clearSearch() {
        searchQuery = ""
        searchResults = null
        searchRestoreKey = null
    }

    /** Forgets the recent searches of this account. */
    fun clearRecentSearches() {
        history?.clear()
        recentSearches = emptyList()
    }

    /** Opens an album found by its name, in Albums; Back then returns to the search. */
    fun openAlbumFromSearch(album: Album) {
        openAlbum(album)
        homeOrigin = null
        fromSearch = true
        tab = Tab.Albums
    }

    /** Opens [album] in Albums; Back then returns to Home, to the element named [returnKey]. */
    fun openAlbumFromHome(album: Album, returnKey: String) {
        openAlbum(album)
        fromSearch = false
        homeOrigin = returnKey
        tab = Tab.Albums
    }

    /** Opens [person] in People; Back then returns to Home, to the element named [returnKey]. */
    fun openPersonFromHome(person: Person, returnKey: String) {
        openPerson(person)
        homeOrigin = returnKey
        tab = Tab.People
    }

    /** Opens the viewer over Home; closing it returns focus to the element named [returnKey]. */
    fun openViewerFromHome(grid: MediaGrid, index: Int, returnKey: String, slideshow: Boolean = false) {
        viewer = Viewer(grid, index, slideshow, homeKey = returnKey)
    }

    /** Opens the viewer on the photos of [memory], over Home. */
    fun openMemory(memory: DayMemory, returnKey: String) {
        val grid = MediaGrid(Feed(viewModelScope, MediaItem::key, fetch = { Page(memory.items, null) }))
        grid.feed.loadMore()
        openViewerFromHome(grid, 0, returnKey)
    }

    /** Plays [album] as a slideshow from its first photo, over Home. */
    fun playAlbum(album: Album, returnKey: String) {
        val grid = MediaGrid(Feed(viewModelScope, MediaItem::key, fetch = { api.albumItems(album, it) }))
        grid.feed.loadMore()
        openViewerFromHome(grid, 0, returnKey, slideshow = true)
    }

    /** Moves the Fotos grid to the newest photo of [month], loading from there if needed. */
    fun jumpTo(month: YearMonth) {
        val state = photos.feed.state.value
        fun inMonth(item: MediaItem) = YearMonth.from(item.localDateTime) == month
        val loadedFirst = state.items.firstOrNull(::inMonth)
        // The window is contiguous, so the month's first loaded item is its newest one when the
        // window starts above that month.
        val startsAbove = state.atTop || state.items.firstOrNull()?.let { YearMonth.from(it.localDateTime) > month } == true
        if (loadedFirst != null && startsAbove) {
            photos.restoreKey = loadedFirst.key
            return
        }
        val zoneOffsetMs = ZoneId.systemDefault().rules.getOffset(Instant.now()).totalSeconds * 1000L
        val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() - zoneOffsetMs - 1
        photos.feed.jumpTo(monthEnd) { items ->
            photos.restoreKey = (items.firstOrNull(::inMonth) ?: items.firstOrNull())?.key
        }
    }

    fun openAlbum(album: Album) {
        albumsRestoreKey = album.key
        openAlbum = AlbumPage(album, MediaGrid(Feed(viewModelScope, MediaItem::key, fetch = { api.albumItems(album, it) })))
            .also { it.grid.feed.loadMore() }
    }

    fun openPerson(person: Person) {
        peopleRestoreKey = person.key
        openPerson = PersonPage(person, MediaGrid(Feed(viewModelScope, MediaItem::key, fetch = { api.personItems(person, it) })))
            .also { it.grid.feed.loadMore() }
    }

    fun openViewer(grid: MediaGrid, index: Int) {
        viewer = Viewer(grid, index)
    }

    /** Where [item] was taken, if Google Photos knows; looked up once per item. */
    suspend fun locationOf(item: MediaItem): String? {
        if (item.key in locations) return locations[item.key]
        return try {
            api.location(item.key).also { locations[item.key] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "location lookup failed", e)
            null
        }
    }

    fun closeViewer(lastKey: String?) {
        val closing = viewer
        // Opened from Home: back to the card or button it came from, not into a grid.
        if (closing?.homeKey != null) homeRestoreKey = closing.homeKey else closing?.grid?.restoreKey = lastKey
        viewer = null
    }

    /**
     * Leaves an open album or person, else moves focus to the first item of the list on screen.
     * Returns false when that item already has focus, i.e. there is nothing left to go back to.
     */
    fun back(): Boolean {
        val toFirst = firstItemMove()
        val inRows = homeFocusedKey?.startsWith(HERO_PREFIX) == false
        when (backAction(tab, openAlbum != null, openPerson != null, homeOrigin != null, onFirstItem = toFirst == null, homeFocusInRows = inRows, openedFromSearch = fromSearch)) {
            BackAction.CloseAlbum -> openAlbum = null
            BackAction.ClosePerson -> openPerson = null
            BackAction.FocusFirstItem -> toFirst?.invoke()
            BackAction.GoHome -> goHome()
            BackAction.GoSearch -> {
                // As with what Home opened: the album closes, and Albums shows its list next time.
                searchRestoreKey = openAlbum?.album?.key
                openAlbum = null
                albumsRestoreKey = null
                fromSearch = false
                tab = Tab.Search
            }
            BackAction.FocusShowcase -> homeRestoreKey = HERO_PLAY
            BackAction.Exit -> return false
        }
        return true
    }

    /** Shows Home with focus where an album or person was opened from, else on the showcase. */
    private fun goHome() {
        val origin = homeOrigin
        if (origin != null) {
            // What Home opened closes with it, so its section shows its list next time.
            // Nor does that list pull focus to it: the next visit starts from the top bar.
            if (tab == Tab.Albums) {
                openAlbum = null
                albumsRestoreKey = null
            }
            if (tab == Tab.People) {
                openPerson = null
                peopleRestoreKey = null
            }
        }
        homeOrigin = null
        homeRestoreKey = origin ?: HERO_PLAY
        tab = Tab.Home
    }

    /** Moves focus to the first item of the list on screen; null when it is already there, or there is none. */
    private fun firstItemMove(): (() -> Unit)? = when (tab) {
        Tab.Home -> null
        Tab.Photos -> {
            val state = photos.feed.state.value
            val first = state.items.firstOrNull()?.key
            when {
                first == null -> null
                // After a date jump the newest photos aren't loaded: start over from the top.
                !state.atTop -> {
                    {
                        photos.feed.jumpTo(System.currentTimeMillis() + 2 * 24 * 60 * 60 * 1000L) { items ->
                            photos.restoreKey = items.firstOrNull()?.key
                        }
                    }
                }
                photos.focusedKey == first -> null
                else -> {
                    { photos.restoreKey = first }
                }
            }
        }
        Tab.Albums -> albums.state.value.items.firstOrNull()?.key
            ?.takeIf { albumsFocusedKey != it }
            ?.let { first -> { albumsRestoreKey = first } }
        Tab.Favorites -> favorites.feed.state.value.items.firstOrNull()?.key
            ?.takeIf { favorites.focusedKey != it }
            ?.let { first -> { favorites.restoreKey = first } }
        Tab.People -> people.state.value.items.firstOrNull()?.key
            ?.takeIf { peopleFocusedKey != it }
            ?.let { first -> { peopleRestoreKey = first } }
        Tab.Search -> searchResults?.let { grid ->
            grid.feed.state.value.items.firstOrNull()?.key
                ?.takeIf { grid.focusedKey != it }
                ?.let { first -> { grid.restoreKey = first } }
        }
    }
}
