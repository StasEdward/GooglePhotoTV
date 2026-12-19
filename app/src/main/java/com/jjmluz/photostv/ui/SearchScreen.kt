package com.jjmluz.photostv.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.jjmluz.photostv.matchingAlbums
import com.jjmluz.photostv.ui.theme.FocusMint

private val QueryWidth = 420.dp

/**
 * Search: say or type what to look for, and Google Photos finds it as its own search box would.
 * Under the words, the albums named like them and then the photos. Before the first search, the
 * searches made here lately.
 */
@Composable
fun SearchTab(vm: MainViewModel) {
    val grid = vm.searchResults
    // Picking a search made before redraws the row it was picked from, and focus would be left
    // nowhere: each pick sends it to the words at the top.
    var picks by remember { mutableIntStateOf(0) }
    val pick: (String) -> Unit = { words ->
        vm.search(words)
        picks++
    }
    Column(Modifier.fillMaxSize()) {
        SearchHeader(vm.searchQuery, vm::search, picks)
        if (grid == null) {
            RecentSearchRow(vm.recentSearches, pick)
            return@Column
        }
        val albums by vm.albums.state.collectAsStateWithLifecycle()
        val matches = remember(albums.items, vm.searchQuery) { matchingAlbums(albums.items, vm.searchQuery) }
        val results by grid.feed.state.collectAsStateWithLifecycle()
        // What stands over the photos: the searches made lately, to make one again, and the albums
        // named like this one. With photos it is the grid's first row and scrolls away with it;
        // without, the grid shows its message over the whole page, and this stands above that.
        val above: @Composable (inGrid: Boolean) -> Unit = { inGrid ->
            Column {
                RecentSearchRow(vm.recentSearches, pick, inGrid)
                if (matches.isNotEmpty()) AlbumMatches(matches, vm::openAlbumFromSearch, inGrid)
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
    val micFocus = remember { FocusRequester() }
    val queryFocus = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf(false) }
    // Focus is being put back on the words by hand: the line must not send it to the voice button.
    var returning by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    // Asked from outside to take focus (a recent search was picked).
    LaunchedEffect(focusQuery) {
        if (focusQuery > 0) {
            returning = true
            queryFocus.requestFocusSafely()
            returning = false
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !heard.isNullOrBlank()) onSearch(heard)
    }

    // Leaving the keyboard, with a search or without, puts focus back on the words.
    LaunchedEffect(editing) {
        if (!editing && edited) {
            returning = true
            queryFocus.requestFocusSafely()
            returning = false
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = PageStartPadding, end = 48.dp, top = 4.dp, bottom = 12.dp)
            // Coming into the line from the top bar or from the results lands on the voice button:
            // on a TV, saying the words is the way that isn't a chore.
            .focusProperties { onEnter = { if (!editing && !returning) micFocus.requestFocus() } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pill(
            text = stringResource(R.string.search_speak),
            icon = Icons.Outlined.Mic,
            onClick = {
                val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLocale.toLanguageTag())
                try {
                    voice.launch(ask)
                } catch (e: ActivityNotFoundException) {
                    // A TV without voice input: the keyboard remains.
                    Log.i("PhotosTV", "Search: no voice input on this device")
                }
            },
            modifier = Modifier.focusRequester(micFocus),
        )
        if (!editing) {
            Pill(
                text = query.ifEmpty { stringResource(R.string.search_hint) },
                icon = Icons.Outlined.Search,
                onClick = {
                    draft = query
                    edited = true
                    editing = true
                },
                modifier = Modifier.width(QueryWidth).focusRequester(queryFocus),
                dim = query.isEmpty(),
            )
        } else {
            val fieldFocus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        editing = false
                        onSearch(draft)
                    },
                ),
                modifier = Modifier
                    .width(QueryWidth)
                    .background(Color.White.copy(alpha = 0.16f), CircleShape)
                    .border(3.dp, FocusMint, CircleShape)
                    .padding(horizontal = 22.dp, vertical = 11.dp)
                    .focusRequester(fieldFocus)
                    // Back first only puts the keyboard away, and the field would then hold on to
                    // focus: Up or Down leaves it, as moving off any other control would.
                    .onPreviewKeyEvent { event ->
                        val away = event.key == Key.DirectionDown || event.key == Key.DirectionUp
                        if (away && event.type == KeyEventType.KeyDown) {
                            keyboard?.hide()
                            editing = false
                        }
                        away
                    },
            )
            LaunchedEffect(Unit) {
                fieldFocus.requestFocusSafely()
                keyboard?.show()
            }
            // Back leaves the keyboard without searching; what was searched for before stays.
            BackHandler {
                keyboard?.hide()
                editing = false
            }
        }
    }
}

/** The searches made here lately, each a button that makes it again. */
@Composable
private fun RecentSearchRow(recent: List<String>, onSearch: (String) -> Unit, inGrid: Boolean = false) {
    if (recent.isEmpty()) return
    Column {
        Text(
            stringResource(R.string.search_recent),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = if (inGrid) 0.dp else PageStartPadding, top = if (inGrid) 0.dp else 12.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(start = if (inGrid) 4.dp else PageStartPadding, end = 8.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(recent, key = { it }) { words -> Pill(text = words, icon = null, onClick = { onSearch(words) }) }
        }
    }
}

/** The albums named like the search. [inGrid]: drawn as the grid's own first row, which brings the page's margins. */
@Composable
private fun AlbumMatches(albums: List<Album>, onOpen: (Album) -> Unit, inGrid: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            stringResource(R.string.tab_albums),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = if (inGrid) 0.dp else PageStartPadding),
        )
        LazyRow(
            contentPadding = PaddingValues(start = if (inGrid) 4.dp else PageStartPadding, end = 8.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(albums, key = { it.key }) { album ->
                LabelCard(
                    url = album.coverUrl(380, 254),
                    title = album.title.ifBlank { stringResource(R.string.album_untitled) },
                    subtitle = pluralStringResource(R.plurals.item_count, album.itemCount, album.itemCount),
                    onClick = { onOpen(album) },
                    modifier = Modifier.size(190.dp, 127.dp),
                    placeholder = Icons.Outlined.PhotoAlbum,
                )
            }
        }
    }
}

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
