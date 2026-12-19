package com.jjmluz.photostv.ui

import androidx.compose.runtime.Composable
import com.jjmluz.photostv.MainViewModel
import com.jjmluz.photostv.R

/** The photos and videos marked as favorites in Google Photos. */
@Composable
fun FavoritesTab(vm: MainViewModel) {
    val grid = vm.favorites
    MediaGridView(
        grid = grid,
        onOpen = { vm.openViewer(grid, it) },
        onSignIn = vm::signOut,
        groupByDay = false,
        emptyTitle = R.string.favorites_empty,
        emptyMessage = R.string.favorites_empty_message,
    )
}
