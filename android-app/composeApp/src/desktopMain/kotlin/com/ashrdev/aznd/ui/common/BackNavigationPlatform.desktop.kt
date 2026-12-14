package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.Dp

// Desktop: P5 (there is no system back dispatcher; the arrow just leaves the screen).
@Composable
actual fun rememberBackArrowAction(onBack: () -> Unit): () -> Unit {
    val currentOnBack by rememberUpdatedState(onBack)
    return { currentOnBack() }
}

// Desktop: P5 (no window blur).
@Composable
actual fun BlurBehindEffect(radius: Dp, dim: Float, dimWithoutBlur: Float?) {}
