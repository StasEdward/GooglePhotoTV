package com.jjmluz.photostv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.jjmluz.photostv.showcaseAlbums
import com.jjmluz.photostv.ui.theme.FocusMint
import kotlinx.coroutines.delay

/** How long the showcase stays on an album, and how long it takes to dissolve into the next. */
private const val SHOWCASE_HOLD_MS = 12_000L
private const val SHOWCASE_FADE_MS = 700

/** What the showcase is showing: an album, or just a picture when the library has no album to show. */
private class Slide(val key: String, val imageUrl: String?, val album: Album?)

/**
 * Home: a showcase that fills the screen with one album after another, with buttons to play it or
 * open it.
 */
@Composable
fun HomeTab(vm: MainViewModel) {
    val albums by vm.albums.state.collectAsStateWithLifecycle()
    val photos by vm.photos.feed.state.collectAsStateWithLifecycle()
    val showcase = remember(albums.items) { showcaseAlbums(albums.items) }
    // No album to show: the newest photo instead, once it's known that there are no albums.
    val newest = photos.items.firstOrNull { !it.isVideo } ?: photos.items.firstOrNull()
    val albumsSettled = albums.items.isNotEmpty() || albums.endReached || albums.error != null
    val slide = when {
        showcase.isNotEmpty() -> showcase[vm.showcaseIndex % showcase.size].let { Slide(it.key, it.coverUrl(1920, 1080), it) }
        albumsSettled && newest != null -> Slide(newest.key, newest.fullUrl(1920, 1080), null)
        else -> null
    }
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

    // Focus goes where the view model asks: the button to start on, or the one Back returns to.
    val restoreKey = vm.homeRestoreKey
    LaunchedEffect(restoreKey, slide.album != null) {
        when (restoreKey) {
            HERO_PLAY -> playFocus.requestFocusSafely()
            HERO_OPEN -> if (slide.album != null) openFocus.requestFocusSafely() else playFocus.requestFocusSafely()
            else -> return@LaunchedEffect
        }
        vm.homeRestoreKey = null
    }

    Box(Modifier.fillMaxSize()) {
        Crossfade(slide, animationSpec = tween(SHOWCASE_FADE_MS), label = "showcase") { shown -> ShowcaseSlide(shown) }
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
                modifier = Modifier.focusRequester(playFocus).onFocusChanged {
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
                    modifier = Modifier.focusRequester(openFocus).onFocusChanged {
                        openFocused = it.isFocused
                        vm.homeFocusedKey = trackFocus(vm.homeFocusedKey, HERO_OPEN, it.isFocused)
                    },
                )
            }
        }
    }
}

/** Where the showcase's text starts and where its buttons sit, down from the top of the screen. */
private val ShowcaseTextTop = 64.dp
private val ShowcaseButtonsTop = 245.dp

/** One album of the showcase: its cover across the screen, shaded for the text on its left. */
@Composable
private fun ShowcaseSlide(slide: Slide) {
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
        val album = slide.album ?: return@Box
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
