package com.ashrdev.aznd.ui.common

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberEscapeBack(): (() -> Unit)? {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return null
    // Only when some step or screen can take the press: otherwise the dispatcher would finish the activity.
    return remember(dispatcher) { { if (dispatcher.hasEnabledCallbacks()) dispatcher.onBackPressed() } }
}
