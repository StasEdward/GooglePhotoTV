package com.jjmluz.photostv.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.jjmluz.photostv.AppLocale
import com.jjmluz.photostv.MainViewModel
import com.jjmluz.photostv.R
import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.data.otherSearches
import com.jjmluz.photostv.matchingAlbums
import com.jjmluz.photostv.ui.theme.FocusMint

private val QueryWidth = 420.dp
private val RecentWidth = 360.dp

/** What the keyboard starts from: the last search, selected, so that typing replaces it and nothing has to be erased first. */
internal fun draftOf(query: String) = TextFieldValue(query, TextRange(0, query.length))

/**
 * Android TV's own voice search. It answers a request to listen, hears the words and shows them
 * in its own box, but (seen on a TCL TV with Android TV 14) never hands them back.
 */
private const val TV_VOICE = "com.google.android.katniss"

/**
 * Which of the apps that can listen to ask: [handlers] are their packages and activities, in the
 * system's order. The first that hands the words back; the TV's voice search only when nothing
 * else can listen; none if there is none.
 */
internal fun voiceHandler(handlers: List<Pair<String, String>>): Pair<String, String>? =
    handlers.firstOrNull { it.first != TV_VOICE } ?: handlers.firstOrNull()

/**
 * Search: say or type what to look for, and Google Photos finds it as its own search box would.
 * Under the words, the albums named like them and then the photos. Before the first search, the
 * searches made here lately.
 */
@Composable
fun SearchTab(vm: MainViewModel) {
    val grid = vm.searchResults
    // Picking a search made before, or clearing them, takes away the button that was pressed, and
    // focus would be left nowhere: each sends it to the words at the top.
    var picks by remember { mutableIntStateOf(0) }
    val pick: (String) -> Unit = { words ->
        vm.search(words)
        picks++
    }
    val clear: () -> Unit = {
        vm.clearRecentSearches()
        picks++
    }
    // Searching for nothing ends the search: the words and what they found go away.
    val search: (String) -> Unit = { words -> if (words.isBlank()) vm.clearSearch() else vm.search(words) }
    Column(Modifier.fillMaxSize()) {
        SearchHeader(vm.searchQuery, search, picks)
        if (grid == null) {
            RecentSearchRow(vm.recentSearches, pick, clear)
            return@Column
        }
        val albums by vm.albums.state.collectAsStateWithLifecycle()
        val matches = remember(albums.items, vm.searchQuery) { matchingAlbums(albums.items, vm.searchQuery) }
        val results by grid.feed.state.collectAsStateWithLifecycle()
        val others = remember(vm.recentSearches, vm.searchQuery) { otherSearches(vm.recentSearches, vm.searchQuery) }
        // What stands over the photos: the searches made lately, to make one again, and the albums
        // named like this one. With photos it is the grid's first row and scrolls away with it;
        // without, the grid shows its message over the whole page, and this stands above that.
        val above: @Composable (inGrid: Boolean) -> Unit = { inGrid ->
            Column {
                RecentSearchRow(others, pick, clear, inGrid)
                if (matches.isNotEmpty()) {
                    AlbumMatches(matches, vm::openAlbumFromSearch, vm.searchRestoreKey, { vm.searchRestoreKey = null }, inGrid)
                }
            }
        }
        if (results.items.isEmpty()) above(false)
        // A new search is a new grid: nothing of the one before carries over.
        key(grid) {
            MediaGridView(
                grid = grid,
                onOpen = { vm.openViewer(grid, it) },
                onSignIn = vm::signOut,
                groupByDay = false,
                modifier = Modifier.weight(1f),
                title = { above(true) },
                emptyTitle = R.string.search_empty,
                emptyMessage = R.string.search_empty_message,
            )
        }
    }
}

/** The line to search from: a button to say the words, and the words themselves, which open the keyboard. */
@Composable
private fun SearchHeader(query: String, onSearch: (String) -> Unit, focusQuery: Int) {
    val context = LocalContext.current
    val micFocus = remember { FocusRequester() }
    val queryFocus = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    // How many times typing was left with a search, Back, Up or Down: each puts focus on the words.
    var leaves by remember { mutableIntStateOf(0) }
    // Focus is being put back on the words by hand: the line must not send it to the voice button.
    var returning by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(draftOf("")) }
    // The app that listens, if the TV has one; without it there is no button to say the words.
    val listener = remember {
        val handlers = context.packageManager
            .queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName to it.activityInfo.name }
        voiceHandler(handlers)
    }

    // Focus goes to the words when typing is left, and when asked from outside (a recent search
    // was picked). Not when focus walked off the field by itself: it is then where it was sent.
    LaunchedEffect(focusQuery, leaves) {
        if (focusQuery + leaves > 0) {
            returning = true
            try {
                queryFocus.requestFocusSafely()
            } finally {
                returning = false
            }
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        // Whether words came back, never the words.
        Log.i("PhotosTV", "Search: voice input came back with ${if (heard.isNullOrBlank()) "nothing" else "words"}")
        if (result.resultCode == Activity.RESULT_OK && !heard.isNullOrBlank()) onSearch(heard)
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = PageStartPadding, end = 48.dp, top = 4.dp, bottom = 12.dp)
            // Coming into the line from the top bar or from the results lands on the voice button,
            // where there is one: on a TV, saying the words is the way that isn't a chore.
            .focusProperties { onEnter = { if (!editing && !returning) (if (listener != null) micFocus else queryFocus).requestFocus() } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (listener != null) {
            Pill(
                text = stringResource(R.string.search_speak),
                icon = Icons.Outlined.Mic,
                onClick = {
                    val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLocale.toLanguageTag())
                        // A TV may have two apps that listen, and the system would stop to ask which: name one.
                        .setClassName(listener.first, listener.second)
                    try {
                        voice.launch(ask)
                    } catch (e: ActivityNotFoundException) {
                        // It was there a moment ago: the keyboard remains.
                        Log.i("PhotosTV", "Search: voice input is gone")
                    }
                },
                modifier = Modifier.focusRequester(micFocus),
            )
        }
        if (!editing) {
            Pill(
                text = query.ifEmpty { stringResource(R.string.search_hint) },
                icon = Icons.Outlined.Search,
                onClick = {
                    draft = draftOf(query)
                    editing = true
                },
                modifier = Modifier.width(QueryWidth).focusRequester(queryFocus),
                dim = query.isEmpty(),
            )
        } else {
            val fieldFocus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            // The field has focus. Typing lasts exactly as long: a field left open behind focus
            // would keep its frame, its old words and the Back key.
            var focused by remember { mutableStateOf(false) }
            val leave = {
                keyboard?.hide()
                editing = false
                leaves++
            }
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        val words = draft.text
                        leave()
                        onSearch(words)
                    },
                ),
                modifier = Modifier
                    .width(QueryWidth)
                    .background(Color.White.copy(alpha = 0.16f), CircleShape)
                    .border(3.dp, if (focused) FocusMint else Color.Transparent, CircleShape)
                    .padding(horizontal = 22.dp, vertical = 11.dp)
                    .focusRequester(fieldFocus)
                    // With the keyboard away, a real remote's arrows move focus off the field by
                    // themselves (to the voice button, on Left): typing is over then, and focus
                    // stays where it went.
                    .onFocusChanged { state ->
                        if (focused && !state.isFocused) {
                            keyboard?.hide()
                            editing = false
                        }
                        focused = state.isFocused
                    }
                    // Up or Down leaves the field for the words it was opened from, on a real
                    // remote and on a keyboard, whose arrows would only move the cursor.
                    .onPreviewKeyEvent { event ->
                        val away = event.key == Key.DirectionDown || event.key == Key.DirectionUp
                        if (away && event.type == KeyEventType.KeyDown) leave()
                        away
                    },
            )
            LaunchedEffect(Unit) {
                fieldFocus.requestFocusSafely()
                keyboard?.show()
            }
            // Back leaves the keyboard without searching; what was searched for before stays.
            BackHandler { leave() }
        }
    }
}

/** The searches made here lately, each a button that makes it again, and after them one that forgets them all. */
@Composable
private fun RecentSearchRow(recent: List<String>, onSearch: (String) -> Unit, onClear: () -> Unit, inGrid: Boolean = false) {
    if (recent.isEmpty()) return
    Column {
        Text(
            stringResource(R.string.search_recent),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = if (inGrid) 0.dp else PageStartPadding, top = if (inGrid) 0.dp else 12.dp),
        )
        LazyRow(
            modifier = Modifier.endsAtItsLast(),
            contentPadding = PaddingValues(start = if (inGrid) 4.dp else PageStartPadding, end = if (inGrid) 8.dp else 48.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Words said to a microphone can run long: a button shows their beginning.
            items(recent, key = { it }) { words ->
                Pill(text = words, icon = null, onClick = { onSearch(words) }, modifier = Modifier.widthIn(max = RecentWidth))
            }
            // No search has a line break in it, so this key is no search's.
            item(key = "\n") { Pill(text = stringResource(R.string.search_clear), icon = Icons.Outlined.Delete, onClick = onClear, dim = true) }
        }
    }
}

/**
 * The albums named like the search. Coming back from one of them ([restoreKey]), it takes focus
 * again. [inGrid]: drawn as the grid's own first row, which brings the page's margins.
 */
@Composable
private fun AlbumMatches(albums: List<Album>, onOpen: (Album) -> Unit, restoreKey: String?, onRestored: () -> Unit, inGrid: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            stringResource(R.string.tab_albums),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = if (inGrid) 0.dp else PageStartPadding),
        )
        LazyRow(
            modifier = Modifier.endsAtItsLast(),
            contentPadding = PaddingValues(start = if (inGrid) 4.dp else PageStartPadding, end = if (inGrid) 8.dp else 48.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(albums, key = { it.key }) { album ->
                val focus = remember { FocusRequester() }
                if (album.key == restoreKey) {
                    LaunchedEffect(restoreKey) {
                        focus.requestFocusSafely()
                        onRestored()
                    }
                }
                LabelCard(
                    url = album.coverUrl(380, 254),
                    title = album.title.ifBlank { stringResource(R.string.album_untitled) },
                    subtitle = pluralStringResource(R.plurals.item_count, album.itemCount, album.itemCount),
                    onClick = { onOpen(album) },
                    modifier = Modifier.size(190.dp, 127.dp).focusRequester(focus),
                    placeholder = Icons.Outlined.PhotoAlbum,
                )
            }
        }
    }
}

/** A row that Right does not leave: past its last button there is nothing, and focus would jump to the account at the top. */
private fun Modifier.endsAtItsLast() =
    focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }.focusGroup()

/** A rounded button of the search page: words, with an icon before them if there is one. [dim]: the words are a hint. */
@Composable
private fun Pill(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, dim: Boolean = false) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.12f),
            focusedContainerColor = Color.White.copy(alpha = 0.24f),
            pressedContainerColor = Color.White.copy(alpha = 0.32f),
            contentColor = Color.White.copy(alpha = if (dim) 0.6f else 1f),
            focusedContentColor = Color.White,
            pressedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, FocusMint), shape = CircleShape)),
    ) {
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Box { Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
