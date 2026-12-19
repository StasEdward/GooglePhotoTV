package com.jjmluz.photostv.ui

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.jjmluz.photostv.FrameActivity
import com.jjmluz.photostv.MainViewModel
import com.jjmluz.photostv.R
import com.jjmluz.photostv.Tab
import com.jjmluz.photostv.ui.theme.FocusMint
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Height of the top bar, which Home draws its picture under. */
val TopBarHeight = 64.dp

@get:StringRes
private val Tab.label: Int
    get() = when (this) {
        Tab.Home -> R.string.tab_home
        Tab.Photos -> R.string.tab_photos
        Tab.Albums -> R.string.tab_albums
        Tab.Favorites -> R.string.tab_favorites
        Tab.People -> R.string.tab_people
        Tab.Search -> R.string.tab_search
    }

private val ClockFormat = DateTimeFormatter.ofPattern("HH:mm")

/**
 * The sections along the top, with the clock and the account at the end. Moving focus along the
 * sections switches page; a click re-selects the current one, which leaves an open album or person.
 * With [transparent] the bar has no background of its own, for a page that draws under it.
 */
@Composable
fun TopBar(vm: MainViewModel, transparent: Boolean, modifier: Modifier = Modifier) {
    val tabs = Tab.entries
    val selected = tabs.indexOf(vm.tab)
    val requesters = remember { tabs.map { FocusRequester() } }
    val context = LocalContext.current
    Box(
        modifier
            .fillMaxWidth()
            .height(TopBarHeight)
            .background(
                // Over a picture, a shade keeps the labels readable; elsewhere the page's own colour.
                if (transparent) Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent))
                else Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)),
            )
            // Nothing is above the top bar, so Up there reloads the library instead.
            .onKeyEvent { event ->
                val up = event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown
                if (up && event.nativeKeyEvent.repeatCount == 0) vm.refresh()
                up
            }
            .padding(horizontal = 28.dp),
    ) {
        Icon(
            Icons.Outlined.PhotoLibrary,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.CenterStart).size(30.dp),
        )
        // The label that has focus, or -1 when focus is elsewhere.
        var focusedIndex by remember { mutableIntStateOf(-1) }
        Row(
            Modifier
                .align(Alignment.Center)
                // Left and right along the row switch section as they go. It is the key press that
                // switches, not focus arriving: focus also lands here by itself when the page it
                // was on goes away, and that must not change section.
                .onPreviewKeyEvent { event ->
                    val step = when (event.key) {
                        Key.DirectionRight -> 1
                        Key.DirectionLeft -> -1
                        else -> return@onPreviewKeyEvent false
                    }
                    val target = focusedIndex + step
                    if (focusedIndex < 0 || target !in tabs.indices) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        if (vm.tab != tabs[target]) vm.select(tabs[target])
                        requesters[target].requestFocus()
                    }
                    true
                }
                // Coming into the row, land on the section that is showing: not the nearest label,
                // nor the one focus was on last, since the section also changes away from the bar.
                .focusProperties { onEnter = { requesters[selected].requestFocus() } }
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { i, tab ->
                SectionLabel(
                    text = stringResource(tab.label),
                    // Search is a magnifier, as everywhere; its name is what a screen reader says.
                    icon = if (tab == Tab.Search) Icons.Outlined.Search else null,
                    selected = i == selected,
                    onClick = { vm.select(tab) },
                    modifier = Modifier
                        .focusRequester(requesters[i])
                        .onFocusChanged {
                            if (it.isFocused) focusedIndex = i else if (focusedIndex == i) focusedIndex = -1
                        },
                )
            }
        }
        Row(
            Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Clock()
            AccountButton(
                vm.profile,
                otherAccounts = vm.otherAccounts,
                onSwitch = vm::switchAccount,
                onAdd = vm::addAccount,
                onSignOut = vm::signOut,
                onFrame = { context.startActivity(Intent(context, FrameActivity::class.java)) },
                takeFocus = vm.refocusAccount.also { vm.refocusAccount = false },
            )
        }
    }
}

/** A section's name: bold over a white line when it is the one showing, framed while focused. */
@Composable
private fun SectionLabel(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.08f),
            pressedContainerColor = Color.White.copy(alpha = 0.16f),
            contentColor = if (selected) Color.White else Color.White.copy(alpha = 0.82f),
            focusedContentColor = Color.White,
            pressedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, FocusMint), shape = shape)),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                Icon(icon, contentDescription = text, modifier = Modifier.size(22.dp))
            } else {
                Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
            Box(
                Modifier
                    .padding(top = 5.dp)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(if (selected) Color.White else Color.Transparent, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun Clock() {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            // Wake just after the minute turns.
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
        }
    }
    Text(now.format(ClockFormat), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}
