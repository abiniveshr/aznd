package com.ashrdev.aznd.ui.home

import com.ashrdev.aznd.ui.common.pagerInput
import com.ashrdev.aznd.ui.decor.decorated
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import com.ashrdev.aznd.ui.theme.Space
import kotlin.math.abs
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.ashrdev.aznd.ui.common.PagerBackStep
import com.ashrdev.aznd.ui.common.SlidingPageActions
import com.ashrdev.aznd.ui.common.SlidingPageTitle
import com.ashrdev.aznd.ui.common.TrayBackStep
import com.ashrdev.aznd.ui.common.TrayMemory
import com.ashrdev.aznd.ui.common.besideRail
import com.ashrdev.aznd.ui.common.bottomBarClearance
import com.ashrdev.aznd.ui.common.isRailLayout
import com.ashrdev.aznd.ui.common.railWidth
import com.ashrdev.aznd.ui.common.rememberTrayState
import com.ashrdev.aznd.ui.common.settleTo
import com.ashrdev.aznd.ui.common.share.FlexPreset
import com.ashrdev.aznd.ui.common.share.route
import com.ashrdev.aznd.ui.common.AppTopBar
import com.ashrdev.aznd.ui.navigation.Destination
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.themedFill
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.ashrdev.aznd.ui.dashboard.DashboardStore
import com.ashrdev.aznd.ui.dashboard.DashboardViewModel
import com.ashrdev.aznd.ui.dashboard.rememberDashboardData
import com.ashrdev.aznd.data.nutrition.NutritionTargetsStore

@Composable
fun HomeScreen(
    workoutViewModel: WorkoutViewModel,
    streakViewModel: StreakViewModel,
    dashboardViewModel: DashboardViewModel,
    dashboardStore: DashboardStore,
    nutritionTargets: NutritionTargetsStore,
    homeSignal: Int,
    // The page the Home signal jumps to (Ctrl+1/2/3 from other screens); the Dashboard for the Home button.
    homePageTarget: Int = HomePageId.DASHBOARD.ordinal,
    onNavigate: (String) -> Unit
) {
    val pages = HomePageId.entries
    val homeIndex = HomePageId.DASHBOARD.ordinal
    // Back from a screen lands on the page you left (History / Home / Dashboard).
    var lastPage by rememberSaveable { mutableIntStateOf(homeIndex) }
    val pagerState = rememberPagerState(initialPage = lastPage, pageCount = { pages.size })
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { lastPage = it }
    }

    // The Home button on other screens asks for the middle Dashboard page specifically.
    var handledSignal by rememberSaveable { mutableIntStateOf(homeSignal) }
    LaunchedEffect(homeSignal) {
        if (homeSignal != handledSignal) {
            handledSignal = homeSignal
            pagerState.scrollToPage(homePageTarget.coerceIn(0, pages.lastIndex))
        }
    }
    val rail = isRailLayout()
    val tray = rememberTrayState()
    // Only whether the tray is open is read while composing; its drag is read where the scrim draws.
    val trayOpen by remember { derivedStateOf { tray.value > 0f } }
    // This screen has no Back button, so a pending "keep the bar pulled up" ends here.
    LaunchedEffect(Unit) { TrayMemory.clear() }
    val scope = rememberCoroutineScope()
    val bottomClearance = bottomBarClearance()

    // The dashboard's own pager lives here so the top bar's page tabs can follow and drive it (large devices).
    val dashboardPager = rememberPagerState(pageCount = { dashboardStore.activePresets.size })
    val dashboardPageNames = dashboardStore.activePresets.map { it.name }
    val dashboardData = rememberDashboardData(workoutViewModel, streakViewModel, dashboardViewModel, dashboardStore, nutritionTargets)

    val pagePosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction }
    val onDashboard by remember { derivedStateOf { pagerState.currentPage == homeIndex } }

    fun goToPage(index: Int) {
        scope.launch { pagerState.animateScrollToPage(index) }
    }

    PagerBackStep(pagerState, homeIndex)
    TrayBackStep(tray)

    val barAndScrim: @Composable (Modifier) -> Unit = { barModifier ->
        if (trayOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(Color.Black.copy(alpha = 0.45f * tray.value.coerceIn(0f, 1f))) }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { scope.launch { tray.settleTo(0f) } }
            )
        }
        HomeBottomBar(
            pagerState = pagerState,
            tray = tray,
            onSelectPage = { goToPage(it) },
            onOpenSettings = { onNavigate(Destination.Settings.route) },
            onShare = { onNavigate(FlexPreset.HOME.route()) },
            modifier = barModifier
        )
    }
    Box(
        modifier = Modifier.fillMaxSize().themedFill(ThemeColor.BACKGROUND)
    ) {
    Scaffold(
        modifier = Modifier.fillMaxSize().besideRail(railWidth()).decorated(com.ashrdev.aznd.ui.decor.DecorTypes.SCREEN, behind = true).decorated(com.ashrdev.aznd.ui.decor.DecorTypes.SCREEN),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            AppTopBar(
                // Title and the Dashboard-only Tune button follow the swipe instead of popping at 50 %.
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SlidingPageTitle(
                            pageCount = pages.size,
                            position = pagePosition,
                            title = { pages[it].title }
                        )
                        // Beside the Dashboard title: its pages as tabs, fading out as you swipe to History or Apps.
                        if (rail && dashboardPageNames.size > 1 && onDashboard) {
                            Spacer(Modifier.width(Space.xl))
                            DashPageTabs(
                                names = dashboardPageNames,
                                position = { dashboardPager.currentPage + dashboardPager.currentPageOffsetFraction },
                                onSelect = { i -> scope.launch { dashboardPager.animateScrollToPage(i) } },
                                modifier = Modifier.graphicsLayer { alpha = (1f - 2f * abs(pagePosition() - homeIndex)).coerceIn(0f, 1f) }
                            )
                        }
                    }
                },
                actions = {
                    SlidingPageActions(pageCount = pages.size, position = pagePosition) { page ->
                        if (page == homeIndex) {
                            IconButton(onClick = { onNavigate(Destination.DashboardSettings.route) }) {
                                Icon(Icons.Default.Tune, contentDescription = "Dashboard settings")
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().pagerInput(pagerState)
            ) { page ->
                when (pages[page]) {
                    HomePageId.HISTORY -> HistoryPage(
                        workoutViewModel = workoutViewModel,
                        onNavigate = onNavigate,
                        bottomPadding = bottomClearance
                    )
                    HomePageId.DASHBOARD -> DashboardPage(
                        store = dashboardStore,
                        data = dashboardData,
                        onNavigate = onNavigate,
                        pager = dashboardPager,
                        // Long press: edit mode for the page you're on.
                        onEdit = { presetId, widget -> onNavigate(Destination.DashboardEdit.createRoute(presetId, widget)) },
                        bottomPadding = bottomClearance
                    )
                    HomePageId.APPS -> AppsPage(
                        onNavigate = onNavigate,
                        bottomPadding = bottomClearance
                    )
                }
            }

            if (!rail) {
    barAndScrim(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
    if (rail) barAndScrim(Modifier.align(Alignment.CenterStart))
    }
}
