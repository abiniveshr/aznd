package com.ashrdev.aznd.ui.common

import com.ashrdev.aznd.ui.decor.decorated
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.components.Button
import com.ashrdev.aznd.ui.components.TopAppBar
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.ui.theme.ThemeColor
import com.ashrdev.aznd.ui.theme.themedFill
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val PrimaryButtonHeight = 64.dp
private val PrimaryButtonGap: Dp get() = Space.lg

// Every screen except the Home pager sits inside this: top bar with a title and a Back button on
// its left, content, and the persistent bottom bar (optional actions, pull up for Home /
// Settings / Manage data). Pass [subPages] on screens with swipeable subpages: the bar then shows
// their tabs instead of [third] / [extraActions].
// `content` receives padding whose bottom value keeps your list clear of the bar (and of the
// big primary button when there is one).
//
// Swipeable screens: chrome that belongs to ONE page must not be picked with
// `pagerState.currentPage` (it would snap at the halfway point). Use the page* parameters instead,
// which follow the swipe (see PagedChrome.kt):
//  - [pageTitle] / [pageSubtitle]: per-page title, drifts and cross-fades with the finger.
//  - [pageTopBarActions]: per-page top bar buttons, same motion; only the nearest page takes taps.
//    [topBarActions] stays for buttons every page shares (they don't move).
//  - [pagePrimaryActions]: per-page big bottom buttons (0-2 per page); they slide 1:1 with the page.
// A pager without bottom-bar tabs (e.g. the session's exercise cards) can drive the same page*
// parameters by passing [pageCount] + [pagePosition] instead of [subPages].
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenScaffold(
    title: String,
    // Small second line under the title (e.g. the workout name under the exercise name).
    subtitle: String? = null,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenSettings: () -> Unit,
    third: ThirdAction? = null,
    extraActions: List<ThirdAction> = emptyList(),
    primaryAction: PrimaryAction? = null,
    // Shown next to [primaryAction], splitting the big button in two (e.g. Add workout | Empty workout).
    secondaryAction: PrimaryAction? = null,
    // Keep the space for the big button even when it is not shown (pager pages that don't have it).
    reservePrimarySpace: Boolean = primaryAction != null,
    settingsEnabled: Boolean = true,
    manageDataEnabled: Boolean = true,
    subPages: SubPageBar? = null,
    topBarActions: @Composable RowScope.() -> Unit = {},
    pageTitle: ((page: Int) -> String)? = null,
    pageSubtitle: ((page: Int) -> String?)? = null,
    pageTopBarActions: (@Composable RowScope.(page: Int) -> Unit)? = null,
    pagePrimaryActions: ((page: Int) -> List<PrimaryAction>)? = null,
    // Only for pagers without tabs; ignored when [subPages] is given (it carries both).
    pageCount: Int = 0,
    pagePosition: (() -> Float)? = null,
    // Makes the title tappable (the preset editor renames with it); null leaves it as plain text.
    onTitleClick: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    val tray = rememberTrayState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val imeVisible = WindowInsets.isImeVisible
    val hasMainRow = subPages != null || third != null || extraActions.isNotEmpty()
    val clearance = bottomBarClearance(hasMainRow)
    val barHeight = bottomBarHeight(hasMainRow)
    val rail = isRailLayout()
    val sideRail = if (rail && !imeVisible) railWidth(hasMainRow) else 0.dp
    val trayTravelPx = if (rail) 0f else with(density) { TabsHeight.toPx() }
    // Where per-page chrome takes its swipe position from: the tabs, or a bare pager.
    val chromeCount = subPages?.pages?.size ?: pageCount
    val chromePosition = subPages?.position ?: pagePosition?.takeIf { pageCount > 0 }
    val pagedPrimary = if (chromePosition != null) pagePrimaryActions else null
    val reserve = if (reservePrimarySpace || pagedPrimary != null) PrimaryButtonHeight + PrimaryButtonGap else 0.dp

    // Back steps (see BackNavigation.kt): side page -> home page first, the tray before that.
    // Content registered below this point (open sections, selections) wins over both.
    subPages?.pagerState?.let { PagerBackStep(it, subPages.homePage) }
    TrayBackStep(tray)
    val backArrow = rememberBackArrowAction(onBack)

    // Landscape: the rail sits on the right edge at full height, so the page (top bar included) gives it its width.
    Box(
        modifier = Modifier.fillMaxSize().themedFill(ThemeColor.BACKGROUND)
    ) {
    Scaffold(
        // The screen's fill (gradient / pattern included) is painted by the wrapper; Material's own
        // container is see-through, so its content colour is set by hand.
        modifier = Modifier.padding(end = sideRail).decorated(com.ashrdev.aznd.ui.decor.DecorTypes.SCREEN, behind = true).decorated(com.ashrdev.aznd.ui.decor.DecorTypes.SCREEN),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = {
                  Box(modifier = if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier) {
                    if (chromePosition != null && pageTitle != null) {
                        SlidingPageTitle(
                            pageCount = chromeCount,
                            position = chromePosition,
                            title = pageTitle,
                            subtitle = pageSubtitle
                        )
                    } else if (subtitle == null) {
                        // The title stops growing with the font and may use two lines, so it keeps its meaning at large text.
                        CappedFont(1.0f) { BarTitle(title) }
                    } else {
                        Column {
                            CappedFont(1.0f) { BarTitle(title) }
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                  }
                },
                navigationIcon = {
                    IconButton(onClick = backArrow) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (chromePosition != null && pageTopBarActions != null) {
                        SlidingPageActions(
                            pageCount = chromeCount,
                            position = chromePosition,
                            actions = pageTopBarActions
                        )
                    }
                    topBarActions()
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
        ) {
            content(PaddingValues(bottom = if (imeVisible) Space.lg else clearance + reserve))

            // The bar steps aside while the keyboard is open so it never eats typing space.
            if (!imeVisible) {
                PrimaryActionHost(
                    tray = tray,
                    primaryAction = primaryAction,
                    secondaryAction = secondaryAction,
                    pagedPrimary = pagedPrimary,
                    chromePosition = chromePosition,
                    chromeCount = chromeCount,
                    barHeight = barHeight,
                    trayTravelPx = trayTravelPx
                )

                if (!rail) {
                    TrayScrim(tray = tray, onDismiss = { scope.launch { tray.settleTo(0f) } })
                    ScreenBottomBar(
                        onHome = onHome,
                        tray = tray,
                        onOpenSettings = onOpenSettings,
                        third = third,
                        extraActions = extraActions,
                        settingsEnabled = settingsEnabled,
                        manageDataEnabled = manageDataEnabled,
                        subPages = subPages,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
    if (rail && !imeVisible) {
        TrayScrim(tray = tray, onDismiss = { scope.launch { tray.settleTo(0f) } })
        ScreenBottomBar(
            onHome = onHome,
            tray = tray,
            onOpenSettings = onOpenSettings,
            third = third,
            extraActions = extraActions,
            settingsEnabled = settingsEnabled,
            manageDataEnabled = manageDataEnabled,
            subPages = subPages,
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
    }
}

// Big action button: rides up with the bar as it's pulled, fading out as it goes. Per-page buttons
// also slide sideways 1:1 with their page. Composed only while the tray is shut enough; offset and
// alpha are read at layout / draw time, so a pull never recomposes it.
@Composable
private fun BoxScope.PrimaryActionHost(
    tray: Animatable<Float, AnimationVector1D>,
    primaryAction: PrimaryAction?,
    secondaryAction: PrimaryAction?,
    pagedPrimary: ((page: Int) -> List<PrimaryAction>)?,
    chromePosition: (() -> Float)?,
    chromeCount: Int,
    barHeight: Dp,
    trayTravelPx: Float
) {
    val visible by remember(tray) { derivedStateOf { tray.value < 0.98f } }
    if ((pagedPrimary == null && primaryAction == null) || !visible) return
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(bottom = barHeight + PrimaryButtonGap)
            .offset { IntOffset(0, -(trayTravelPx * tray.value).roundToInt()) }
            .graphicsLayer { alpha = (1f - tray.value).coerceIn(0f, 1f) }
    ) {
        if (pagedPrimary != null && chromePosition != null) {
            PageSlider(
                pageCount = chromeCount,
                position = chromePosition,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                PrimaryButtonRow(pagedPrimary(page))
            }
        } else {
            PrimaryButtonRow(listOfNotNull(primaryAction, secondaryAction))
        }
    }
}

// Dims the screen while the tray is up; a tap on it closes the tray. Only its presence is composed
// state (it flips at the ends); the dimming itself is drawn.
@Composable
private fun TrayScrim(
    tray: Animatable<Float, AnimationVector1D>,
    onDismiss: () -> Unit
) {
    val shown by remember(tray) { derivedStateOf { tray.value > 0f } }
    if (!shown) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Color.Black, alpha = 0.45f * tray.value.coerceIn(0f, 1f))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    )
}

/** One or two big buttons side by side, with the screen's side margins. Empty list = nothing. */
@Composable
private fun PrimaryButtonRow(actions: List<PrimaryAction>) {
    if (actions.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg),
        horizontalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        for (action in actions) {
            Button(
                onClick = action.onClick,
                enabled = action.enabled,
                modifier = Modifier
                    .weight(1f)
                    .height(PrimaryButtonHeight)
            ) {
                // Large text: the icon goes and the label may use two lines, so "New" / "Freestyle" never shrink to "Ne".
                val large = isLargeText() || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
                if (!large) {
                    Icon(action.icon, contentDescription = null)
                    Spacer(modifier = Modifier.width(Space.sm))
                }
                CappedFont(1.0f) {
                    Text(action.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}
