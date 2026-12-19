package com.jjmluz.photostv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.jjmluz.photostv.AppLocale
import com.jjmluz.photostv.HERO_OPEN
import com.jjmluz.photostv.HERO_PLAY
import com.jjmluz.photostv.MainViewModel
import com.jjmluz.photostv.R
import com.jjmluz.photostv.data.Album
import com.jjmluz.photostv.Slide
import com.jjmluz.photostv.needsMoreAlbums
import com.jjmluz.photostv.recentCards
import com.jjmluz.photostv.showcaseAlbums
import com.jjmluz.photostv.showcaseSlide
import com.jjmluz.photostv.ui.theme.FocusMint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** How long the showcase stays on an album, and how long it takes to dissolve into the next. */
private const val SHOWCASE_HOLD_MS = 12_000L
private const val SHOWCASE_FADE_MS = 700

/** How many cards a row shows at most. */
private const val ROW_CARDS = 15

/** The pause before Home asks for another page of albums. */
private const val ALBUM_PAGE_GAP_MS = 700L

/** The showcase, measured from under the top bar: the first row starts right below it. */
private val ShowcaseHeight = 274.dp
private val ShowcaseButtonsTop = 181.dp
private val ShowcaseTextTop = 0.dp

private val RowCardWidth = 190.dp
private val RowCardHeight = 140.dp
private val PersonCardSize = 104.dp

/**
 * Home: a showcase that fills the screen with one album after another, with buttons to play it or
 * open it, and under it rows of things to go to: this day in earlier years, albums, people,
 * favorites and the latest photos.
 */
@Composable
fun HomeTab(vm: MainViewModel) {
    val albums by vm.albums.state.collectAsStateWithLifecycle()
    val photos by vm.photos.feed.state.collectAsStateWithLifecycle()
    val showcase = remember(albums.items) { showcaseAlbums(albums.items) }
    // The showcase and the albums row need more than the first page may hold; one page at a time, unhurried.
    LaunchedEffect(albums.items.size, albums.loading, albums.endReached, albums.error) {
        if (needsMoreAlbums(albums.items.size, albums.loading, albums.endReached, albums.error != null, ROW_CARDS)) {
            delay(ALBUM_PAGE_GAP_MS)
            vm.albums.loadMore()
        }
    }
    // No album to show: the newest photo instead, once it's known that there are no albums.
    val newest = photos.items.firstOrNull { !it.isVideo } ?: photos.items.firstOrNull()
    val albumsSettled = albums.items.isNotEmpty() || albums.endReached || albums.error != null
    val slide = showcaseSlide(showcase, vm.showcaseIndex, albumsSettled, newest)
    if (slide == null) {
        val failure = albums.error ?: photos.error
        when {
            failure != null && !albums.loading && !photos.loading -> FeedError(failure, vm::refresh, vm::signOut)
            albumsSettled && photos.endReached ->
                MessageScreen(stringResource(R.string.photos_empty), stringResource(R.string.photos_empty_message))
            else -> LoadingScreen()
        }
        return
    }

    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val playFocus = remember { FocusRequester() }
    val openFocus = remember { FocusRequester() }
    var playFocused by remember { mutableStateOf(false) }
    var openFocused by remember { mutableStateOf(false) }
    val heroFocused = playFocused || openFocused

    // While a button of the showcase has focus, the next album takes over every few seconds.
    LaunchedEffect(heroFocused, showcase.size) {
        if (!heroFocused || showcase.size < 2) return@LaunchedEffect
        while (true) {
            delay(SHOWCASE_HOLD_MS)
            vm.showcaseIndex = (vm.showcaseIndex + 1) % showcase.size
        }
    }
    // On the showcase the page is at its top; the rows scroll it themselves.
    LaunchedEffect(heroFocused) { if (heroFocused) scroll.animateScrollTo(0) }
    LaunchedEffect(scroll) { snapshotFlow { scroll.value > 0 }.collect { vm.homeScrolled = it } }

    // Focus goes where the view model asks: the button to start on, or the one Back returns to.
    // A row's card answers for itself.
    val restoreKey = vm.homeRestoreKey
    LaunchedEffect(restoreKey, slide.album != null) {
        when (restoreKey) {
            HERO_PLAY -> playFocus.requestFocusSafely()
            HERO_OPEN -> if (slide.album != null) openFocus.requestFocusSafely() else playFocus.requestFocusSafely()
            else -> return@LaunchedEffect
        }
        vm.homeRestoreKey = null
    }

    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize()) {
        Crossfade(slide, animationSpec = tween(SHOWCASE_FADE_MS), label = "showcase") { shown -> ShowcaseBackdrop(shown) }
        // Scrolled down to the rows, the picture steps back behind them.
        Box(Modifier.fillMaxSize().background(background.copy(alpha = if (vm.homeScrolled) 0.9f else 0f)))
        // The scrolling part starts under the top bar: a container that reaches behind the bar is not
        // "below" it, and Down from the bar would find nothing to go to.
        Column(Modifier.fillMaxSize().padding(top = TopBarHeight).verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(ShowcaseHeight)) {
                Crossfade(slide, animationSpec = tween(SHOWCASE_FADE_MS), label = "showcase text") { shown -> ShowcaseText(shown) }
                Row(
                    Modifier.align(Alignment.TopStart).padding(start = 32.dp, top = ShowcaseButtonsTop),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ShowcaseButton(
                        text = stringResource(R.string.slideshow),
                        icon = Icons.Filled.PlayArrow,
                        primary = true,
                        onClick = {
                            val album = slide.album
                            if (album != null) vm.playAlbum(album, HERO_PLAY) else vm.openViewerFromHome(vm.photos, 0, HERO_PLAY, slideshow = true)
                        },
                        // Nothing is beside the buttons: Left and Right stay put rather than leap to the top bar.
                        modifier = Modifier.focusRequester(playFocus).focusProperties {
                            left = FocusRequester.Cancel
                            if (slide.album == null) right = FocusRequester.Cancel
                        }.onFocusChanged {
                            playFocused = it.isFocused
                            vm.homeFocusedKey = trackFocus(vm.homeFocusedKey, HERO_PLAY, it.isFocused)
                        },
                    )
                    slide.album?.let { album ->
                        ShowcaseButton(
                            text = stringResource(R.string.open),
                            icon = null,
                            primary = false,
                            onClick = { vm.openAlbumFromHome(album, HERO_OPEN) },
                            modifier = Modifier.focusRequester(openFocus).focusProperties { right = FocusRequester.Cancel }.onFocusChanged {
                                openFocused = it.isFocused
                                vm.homeFocusedKey = trackFocus(vm.homeFocusedKey, HERO_OPEN, it.isFocused)
                            },
                        )
                    }
                }
            }
            HomeRows(vm, scroll)
            Spacer(Modifier.height(27.dp))
        }
    }
}

/** The rows under the showcase. A row with nothing to show, for whatever reason, isn't there. */
@Composable
private fun HomeRows(vm: MainViewModel, scroll: ScrollState) {
    val albums by vm.albums.state.collectAsStateWithLifecycle()
    val people by vm.people.state.collectAsStateWithLifecycle()
    val favorites by vm.favorites.feed.state.collectAsStateWithLifecycle()
    val photos by vm.photos.feed.state.collectAsStateWithLifecycle()
    val months by vm.months.months.collectAsStateWithLifecycle()
    val scanning by vm.months.scanning.collectAsStateWithLifecycle()
    val memories by vm.onThisDay.memories.collectAsStateWithLifecycle()

    // This day in earlier years is looked up last: once the rows that cost nothing extra are in, and
    // once the months are known, so that its requests don't run alongside that scan's.
    val othersIn = !albums.loading && !people.loading && !favorites.loading && !photos.loading
    LaunchedEffect(months, scanning, othersIn) { if (othersIn && !scanning) vm.onThisDay.load(LocalDate.now(), months) }

    HomeRow(vm, scroll, stringResource(R.string.row_on_this_day), "memory", memories, { it.date.toString() }) { memory, _, modifier ->
        val first = memory.items.first()
        LabelCard(
            url = first.thumbnailUrl(THUMB_PX),
            title = memory.date.format(localizedFormatter("dMMMMy")),
            subtitle = pluralStringResource(R.plurals.years_ago, memory.yearsAgo, memory.yearsAgo),
            onClick = { vm.openMemory(memory, "memory:${memory.date}") },
            modifier = modifier.size(RowCardWidth, RowCardHeight),
            focusedScale = 1.08f,
        )
    }
    HomeRow(vm, scroll, stringResource(R.string.tab_albums), "album", albums.items.take(ROW_CARDS), Album::key) { album, _, modifier ->
        LabelCard(
            url = album.coverUrl(380, 280),
            title = album.title.ifBlank { stringResource(R.string.album_untitled) },
            subtitle = null,
            onClick = { vm.openAlbumFromHome(album, "album:${album.key}") },
            modifier = modifier.size(RowCardWidth, RowCardHeight),
            focusedScale = 1.08f,
            placeholder = Icons.Outlined.PhotoAlbum,
        )
    }
    HomeRow(vm, scroll, stringResource(R.string.tab_people), "person", people.items.take(ROW_CARDS), { it.key }) { person, _, modifier ->
        Column(Modifier.width(PersonCardSize), horizontalAlignment = Alignment.CenterHorizontally) {
            ImageTile(
                url = person.faceUrl(THUMB_PX),
                onClick = { vm.openPersonFromHome(person, "person:${person.key}") },
                modifier = modifier.size(PersonCardSize),
                shape = CircleShape,
                focusedScale = 1.08f,
            ) {
                if (person.faceUrl == null) {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center).size(40.dp))
                }
            }
            Text(
                person.name ?: stringResource(R.string.person_unnamed),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
    HomeRow(vm, scroll, stringResource(R.string.tab_favorites), "favorite", favorites.items.take(ROW_CARDS), { it.key }) { item, index, modifier ->
        ImageTile(
            url = item.thumbnailUrl(THUMB_PX),
            onClick = { vm.openViewerFromHome(vm.favorites, index, "favorite:${item.key}") },
            modifier = modifier.size(RowCardWidth, RowCardHeight),
            focusedScale = 1.08f,
        ) {
            item.durationMs?.let { VideoBadge(it, Modifier.align(Alignment.BottomEnd)) }
        }
    }
    HomeRow(vm, scroll, stringResource(R.string.row_recent), "recent", recentCards(photos.items, photos.atTop, ROW_CARDS), { it.key }) { item, index, modifier ->
        ImageTile(
            url = item.thumbnailUrl(THUMB_PX),
            onClick = { vm.openViewerFromHome(vm.photos, index, "recent:${item.key}") },
            modifier = modifier.size(RowCardWidth, RowCardHeight),
            focusedScale = 1.08f,
        ) {
            item.durationMs?.let { VideoBadge(it, Modifier.align(Alignment.BottomEnd)) }
        }
    }
}

/**
 * A titled row of cards. Each card is named "[prefix]:key", which is what the view model asks for
 * to return focus to it. Taking focus, a row scrolls the page so that it sits at the top, under the top bar.
 */
@Composable
private fun <T> HomeRow(
    vm: MainViewModel,
    scroll: ScrollState,
    title: String,
    prefix: String,
    items: List<T>,
    keyOf: (T) -> String,
    card: @Composable (item: T, index: Int, modifier: Modifier) -> Unit,
) {
    if (items.isEmpty()) return
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    var top by remember { mutableIntStateOf(0) }

    // The card to return to may be off to the side: bring it into the row first.
    val restoreKey = vm.homeRestoreKey
    LaunchedEffect(restoreKey, items) {
        val index = items.indexOfFirst { "$prefix:${keyOf(it)}" == restoreKey }
        if (index >= 0 && state.layoutInfo.visibleItemsInfo.none { it.index == index }) state.scrollToItem(index)
    }

    Column(Modifier.fillMaxWidth().onGloballyPositioned { top = it.positionInParent().y.toInt() }) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, top = 6.dp),
        )
        LazyRow(
            state = state,
            // Room for the focused card to grow into.
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            itemsIndexed(items, key = { _, item -> keyOf(item) }) { index, item ->
                val key = "$prefix:${keyOf(item)}"
                val focus = remember { FocusRequester() }
                if (key == restoreKey) {
                    LaunchedEffect(restoreKey) {
                        focus.requestFocusSafely()
                        vm.homeRestoreKey = null
                    }
                }
                card(
                    item,
                    index,
                    Modifier.focusRequester(focus).onFocusChanged {
                        vm.homeFocusedKey = trackFocus(vm.homeFocusedKey, key, it.hasFocus)
                        if (it.hasFocus) {
                            scope.launch {
                                // Focus first scrolls just far enough to show the card. Start after
                                // that has begun, so this scroll is the one that finishes.
                                repeat(2) { withFrameNanos { } }
                                scroll.animateScrollTo(top)
                            }
                        }
                    },
                )
            }
        }
    }
}

/** An album of the showcase as a backdrop: its cover across the screen, shaded for the text on its left. */
@Composable
private fun ShowcaseBackdrop(slide: Slide) {
    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = rememberImageRequest(slide.imageUrl, crossfade = false),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to background.copy(alpha = 0.88f), 0.38f to background.copy(alpha = 0.45f), 0.68f to Color.Transparent),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.42f to Color.Transparent, 0.76f to background.copy(alpha = 0.94f), 1f to background),
            ),
        )
    }
}

/** The showcase's words: the album's name, and when it is from and how much is in it. */
@Composable
private fun ShowcaseText(slide: Slide) {
    val album = slide.album ?: return
    // The text ends where the buttons begin, so a two-line title grows upwards.
    Column(
        Modifier.padding(start = 32.dp, top = ShowcaseTextTop).size(width = 600.dp, height = ShowcaseButtonsTop - ShowcaseTextTop - 16.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            album.title.ifBlank { stringResource(R.string.album_untitled) },
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val count = pluralStringResource(R.plurals.item_count, album.itemCount, album.itemCount)
        Text(
            listOfNotNull(album.month?.let { monthTitle(it, AppLocale) }, count).joinToString(" · "),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.padding(top = 10.dp, start = 3.dp),
        )
    }
}

/** A pill under the showcase's text: white for the main action, glassy for the other. */
@Composable
private fun ShowcaseButton(text: String, icon: ImageVector?, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (primary) Color.White else Color.White.copy(alpha = 0.16f),
            focusedContainerColor = if (primary) Color.White else Color.White.copy(alpha = 0.28f),
            pressedContainerColor = if (primary) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.36f),
            contentColor = if (primary) MaterialTheme.colorScheme.inverseOnSurface else Color.White,
            focusedContentColor = if (primary) MaterialTheme.colorScheme.inverseOnSurface else Color.White,
            pressedContentColor = if (primary) MaterialTheme.colorScheme.inverseOnSurface else Color.White,
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, FocusMint), shape = CircleShape)),
    ) {
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
