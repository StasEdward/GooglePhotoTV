package com.jjmluz.photostv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.jjmluz.photostv.AppLocale
import com.jjmluz.photostv.MainViewModel
import java.time.YearMonth

/** The whole library as a timeline, with the month on screen as its heading and the months down the side. */
@Composable
fun PhotosTab(vm: MainViewModel) {
    val grid = vm.photos
    // On first launch, start with the newest photo focused instead of the tabs.
    val items by grid.feed.state.collectAsStateWithLifecycle()
    val hasItems = items.items.isNotEmpty()
    LaunchedEffect(hasItems) {
        if (hasItems && !vm.initialFocusDone) {
            vm.initialFocusDone = true
            grid.restoreKey = items.items.first().key
        }
    }
    val months by vm.months.months.collectAsStateWithLifecycle()
    val byKey = remember(items.items) { items.items.associateBy { it.key } }
    // The first photo on screen: sets the heading, the panel's current month and where focus returns on close.
    val firstVisible by remember(byKey) {
        derivedStateOf { grid.gridState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { byKey[it.key] } }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(end = TimelineRailWidth)) {
            // The month on screen, as a heading that stays put while the days scroll under it.
            firstVisible?.let { item ->
                Text(
                    monthTitle(YearMonth.from(item.localDateTime), AppLocale),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = PageStartPadding, bottom = 2.dp),
                )
            }
            MediaGridView(
                grid = grid,
                onOpen = { vm.openViewer(grid, it) },
                onSignIn = vm::signOut,
                groupByDay = true,
                modifier = Modifier.weight(1f),
                endPadding = 12.dp,
            )
        }
        if (months.isNotEmpty()) {
            TimelinePanel(
                months = months,
                current = firstVisible?.let { YearMonth.from(it.localDateTime) },
                onPick = vm::jumpTo,
                onClose = { grid.restoreKey = firstVisible?.key },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}
