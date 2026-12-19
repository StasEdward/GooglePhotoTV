package com.jjmluz.photostv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jjmluz.photostv.MainViewModel
import com.jjmluz.photostv.Tab

/** Left margin shared by the top bar's pages. */
val PageStartPadding = 48.dp

/** The signed-in app: the top bar over the page of the section it has selected. */
@Composable
fun MainScreen(vm: MainViewModel) {
    Column(Modifier.fillMaxSize()) {
        TopBar(vm, transparent = false)
        Box(Modifier.weight(1f)) {
            // Keep each section's saveable state while it is off screen.
            val saveable = rememberSaveableStateHolder()
            saveable.SaveableStateProvider(vm.tab) {
                when (vm.tab) {
                    Tab.Photos -> PhotosTab(vm)
                    Tab.Albums -> AlbumsTab(vm)
                    Tab.Favorites -> FavoritesTab(vm)
                    Tab.People -> PeopleTab(vm)
                }
            }
        }
    }
}
