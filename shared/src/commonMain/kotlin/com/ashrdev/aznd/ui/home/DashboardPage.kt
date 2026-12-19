package com.ashrdev.aznd.ui.home

import com.ashrdev.aznd.ui.common.onSecondaryClickAt
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.dashboard.DashBackground
import com.ashrdev.aznd.ui.dashboard.DashGrid
import com.ashrdev.aznd.ui.dashboard.DashWidget
import com.ashrdev.aznd.ui.dashboard.DashMetrics
import com.ashrdev.aznd.ui.dashboard.DashPageDots
import com.ashrdev.aznd.ui.dashboard.DashPreset
import com.ashrdev.aznd.ui.dashboard.DashboardData
import com.ashrdev.aznd.ui.common.isLargeDevice
import com.ashrdev.aznd.ui.common.isRailLayout
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.dashboard.DashboardTargets
import com.ashrdev.aznd.ui.dashboard.LocalDashLook
import com.ashrdev.aznd.ui.dashboard.ProvideDashLook
import com.ashrdev.aznd.ui.dashboard.rememberDashArrangement
import com.ashrdev.aznd.ui.navigation.Destination
import com.ashrdev.aznd.ui.theme.Space

/**
 * The dashboard: its active preset pages, one above the other — scroll up and down to move between
 * them (a tall page scrolls through itself first). Tap a tile to open it; long-press anywhere to
 * edit the page you're on ([onEdit] with -1, or [Destination.DashboardEdit.ADD_WIDGET] from an empty page).
 */
@Composable
fun DashboardPage(
    store: DashboardStore,
    data: DashboardData,
    onNavigate: (String) -> Unit,
    onEdit: (presetId: Int, widget: Int) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    /** The vertical pager of the pages; Home holds it so the top bar's tabs can follow and drive it. */
    pager: PagerState = rememberPagerState { store.activePresets.size }
) {
    val largeDevice = isLargeDevice()
    SideEffect { store.adoptLargeDevice(largeDevice) }
    val pages = store.activePresets
    // Where the rail layout is used the pages are tabs in the top bar; the dots are for phones.
    val tabs = isRailLayout()
    ProvideDashLook(store.look) {
        Box(modifier.fillMaxSize()) {
            DashBackground(store.look)
            VerticalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                key = { pages.getOrNull(it)?.id ?: -it - 1 }
            ) { index ->
                val preset = pages.getOrNull(index) ?: return@VerticalPager
                PresetPage(preset, data, bottomPadding, onNavigate, onEdit)
            }
            if (pages.size > 1 && !tabs) {
                DashPageDots(
                    count = pages.size,
                    position = { pager.currentPage + pager.currentPageOffsetFraction },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = Space.xs, bottom = bottomPadding)
                )
            }
        }
    }
}

@Composable
private fun PresetPage(
    preset: DashPreset,
    data: DashboardData,
    bottomPadding: Dp,
    onNavigate: (String) -> Unit,
    onEdit: (presetId: Int, widget: Int) -> Unit
) {
    val look = LocalDashLook.current
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = (maxWidth - look.side.dp * 2).value
        val viewport = (maxHeight - look.top.dp - bottomPadding).value.coerceAtLeast(DashMetrics.GAP * 10)
        val arrangement = rememberDashArrangement(preset.widgets, preset.layout, data, width, viewport)
        val a = arrangement.arranged
        val aNow by rememberUpdatedState(a)
        val screenDensity = androidx.compose.ui.platform.LocalDensity.current.density
        val dataNow by rememberUpdatedState(data)
        val presetNow by rememberUpdatedState(preset)
        val lookNow by rememberUpdatedState(look)
        val navigateNow by rememberUpdatedState(onNavigate)
        val editNow by rememberUpdatedState(onEdit)
        // Tiles take their own taps and holds. A hold on empty space is taken here, around the
        // scrolling grid: the point is turned into grid coordinates by hand (side and top margins,
        // and how far the page is scrolled) to tell it from a hold on a tile.
        val gestures = Modifier.pointerInput(Unit) {
            detectTapGestures(
                onLongPress = { p ->
                    val onTile = aNow?.hit(p.x / density - lookNow.side, (p.y + scroll.value) / density - lookNow.top) != null
                    if (!onTile) editNow(presetNow.id, -1)
                }
            )
        }.onSecondaryClickAt { p ->
            // Right-click on empty space opens edit mode, like a hold.
            val onTile = aNow?.hit(p.x / screenDensity - lookNow.side, (p.y + scroll.value) / screenDensity - lookNow.top) != null
            if (!onTile) editNow(presetNow.id, -1)
        }
        val open = remember { { w: DashWidget -> navigateNow(DashboardTargets.route(w, dataNow, presetNow.id)) } }
        val hold = remember { { editNow(presetNow.id, -1) } }
        if (preset.widgets.isEmpty()) {
            EmptyPage(preset.name, bottomPadding, gestures) { onEdit(preset.id, Destination.DashboardEdit.ADD_WIDGET) }
        } else if (a != null) {
            DashGrid(
                a = a,
                widgets = preset.widgets,
                data = data,
                viewport = viewport,
                bottomPadding = bottomPadding,
                scroll = scroll,
                modifier = gestures,
                onOpen = open,
                onHold = hold
            )
        }
    }
}

@Composable
private fun EmptyPage(name: String, bottomPadding: Dp, gestures: Modifier, onAdd: () -> Unit) {
    Box(Modifier.fillMaxSize().then(gestures).padding(bottom = bottomPadding), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Text("$name is empty", style = MaterialTheme.typography.titleMedium)
            Text(
                "Add calories, streaks, graphs, shortcuts and more.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(onClick = onAdd) { Text("Add widgets") }
        }
    }
}
