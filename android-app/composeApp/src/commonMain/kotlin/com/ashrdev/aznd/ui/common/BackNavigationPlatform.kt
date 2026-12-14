package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

/**
 * The action for a screen's top-left back arrow. Runs exactly what the system back gesture runs:
 * the innermost enabled BackHandler first (tray, open section, side page...), and the NavHost
 * pop once none is left.
 *
 * Falls back to [onBack] (the screen's "leave this screen" action) when there is no dispatcher or
 * when nothing is enabled to take the press. The second case is what stops the arrow from
 * closing the app: with no enabled callback the dispatcher would finish the activity.
 */
@Composable
expect fun rememberBackArrowAction(onBack: () -> Unit): () -> Unit

/**
 * Blurs and dims whatever is behind the dialog this is placed in (the platform does it where it can; elsewhere
 * nothing happens). See [BlurBehindDialog], which is what screens call.
 */
@Composable
expect fun BlurBehindEffect(radius: androidx.compose.ui.unit.Dp, dim: Float, dimWithoutBlur: Float?)
