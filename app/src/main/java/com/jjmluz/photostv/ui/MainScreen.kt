package com.jjmluz.photostv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
    // Home draws its picture under the bar; the other pages start below it. The bar stays the same
    // composable either way, so focus moving along it survives the switch.
    val home = vm.tab == Tab.Home
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(top = if (home) 0.dp else TopBarHeight)) {
            // Keep each section's saveable state while it is off screen.
            val saveable = rememberSaveableStateHolder()
            saveable.SaveableStateProvider(vm.tab) {
                when (vm.tab) {
                    Tab.Home -> HomeTab(vm)
                    Tab.Photos -> PhotosTab(vm)
                    Tab.Albums -> AlbumsTab(vm)
                    Tab.Favorites -> FavoritesTab(vm)
                    Tab.People -> PeopleTab(vm)
                    Tab.Search -> SearchTab(vm)
                }
            }
        }
        TopBar(vm, transparent = home && !vm.homeScrolled)
    }
}
