package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.Dp

// iOS: the arrow just leaves the screen (iOS has no system back button; the edge-swipe goes through BackHandler).
@Composable
actual fun rememberBackArrowAction(onBack: () -> Unit): () -> Unit {
    val currentOnBack by rememberUpdatedState(onBack)
    return { currentOnBack() }
}

// iOS: no blur behind dialogs (a later polish).
@Composable
actual fun BlurBehindEffect(radius: Dp, dim: Float, dimWithoutBlur: Float?) {}
