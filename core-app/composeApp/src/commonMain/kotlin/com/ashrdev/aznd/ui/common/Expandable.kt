package com.ashrdev.aznd.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * The one expand / collapse motion for the whole app. Every inline dropdown, fold, collapsible card
 * or "more options" section uses [ExpandableContent] and [rememberChevronRotation], so opening and
 * closing always look the same and the content below slides at exactly the same speed both ways.
 *
 * Rules (the main causes of janky collapses):
 *  - Never put `animateContentSize` on a parent whose child is an [ExpandableContent]. Two competing
 *    size animations make the content below stutter. Let the child's own transition do the work.
 *  - In a lazy list, keep a section's header and its body in ONE item, so the items below are pushed
 *    by that item's own size change instead of the body popping in as a separate row.
 *  - Do not use this for DropdownMenu popups; those are menus, not inline sections.
 */
object ExpandMotion {
    const val DURATION_MS = 250
    val easing = FastOutSlowInEasing

    private fun <T> spec() = tween<T>(durationMillis = DURATION_MS, easing = easing)

    val enter: EnterTransition =
        expandVertically(animationSpec = spec(), expandFrom = Alignment.Top) + fadeIn(spec())
    val exit: ExitTransition =
        shrinkVertically(animationSpec = spec(), shrinkTowards = Alignment.Top) + fadeOut(spec())

    /** Spec for chevrons and any other value that should move in step with the section. */
    fun <T> floatSpec() = spec<T>()
}

/** Inline section body that expands / collapses with [ExpandMotion]. */
@Composable
fun ExpandableContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        visible = expanded,
        modifier = modifier,
        enter = ExpandMotion.enter,
        exit = ExpandMotion.exit,
        content = content
    )
}

/** Chevron angle (0 collapsed, 180 expanded) animated with the shared motion. */
@Composable
fun rememberChevronRotation(expanded: Boolean): Float {
    val angle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = ExpandMotion.floatSpec(),
        label = "expandChevron"
    )
    return angle
}
