package com.ashrdev.aznd.ui.common

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch

/*
 * Back behaviour, in ONE place. Change a rule here and it changes on every screen.
 *
 * The rule: back (the system gesture AND the top-left arrow) goes back exactly ONE step:
 *   open section / selection  ->  side page -> middle (home) page  ->  leave the screen.
 * It never jumps straight to Home.
 *
 * How it works: each "step" is a BackHandler. Compose handlers registered LATER (deeper in the
 * content) win over earlier ones, so the innermost enabled step runs first. When no step is
 * enabled the NavHost's own handler pops the screen (MainActivity's goBack path). The arrow just
 * asks the same dispatcher the system gesture asks, so both always do the same thing.
 */

/**
 * The action for a screen's top-left back arrow. Runs exactly what the system back gesture runs:
 * the innermost enabled [BackHandler] first (tray, open section, side page...), and the NavHost
 * pop once none is left.
 *
 * Falls back to [onBack] (the screen's "leave this screen" action) when there is no dispatcher or
 * when nothing is enabled to take the press. The second case is what stops the arrow from
 * closing the app: with no enabled callback the dispatcher would finish the activity.
 */
@Composable
fun rememberBackArrowAction(onBack: () -> Unit): () -> Unit {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val currentOnBack by rememberUpdatedState(onBack)
    return remember(dispatcher) {
        {
            if (dispatcher != null && dispatcher.hasEnabledCallbacks()) {
                dispatcher.onBackPressed()
            } else {
                currentOnBack()
            }
        }
    }
}

/**
 * The pager rule: while [pagerState] is on any page other than [homePage], back animates to
 * [homePage] instead of leaving the screen. ScreenScaffold installs this for every screen that
 * has subpages; use it directly for a pager outside a scaffold (e.g. Home).
 */
@Composable
fun PagerBackStep(pagerState: PagerState, homePage: Int) {
    val scope = rememberCoroutineScope()
    BackHandler(enabled = pagerState.currentPage != homePage) {
        scope.launch { pagerState.animateScrollToPage(homePage) }
    }
}

/** The tray rule: while the pull-up bar is open, back closes it first. */
@Composable
fun TrayBackStep(tray: Animatable<Float, AnimationVector1D>) {
    val scope = rememberCoroutineScope()
    val shown by remember(tray) { derivedStateOf { tray.value > 0f } }
    BackHandler(enabled = shown) { scope.launch { tray.settleTo(0f) } }
}

/**
 * A generic one-step rule: while [active] (a section is open, something is selected...), back
 * runs [undo] instead of leaving the screen. Register it INSIDE the content it undoes so it wins
 * over the page and screen steps.
 */
@Composable
fun BackStep(active: Boolean, undo: () -> Unit) {
    BackHandler(enabled = active, onBack = undo)
}
