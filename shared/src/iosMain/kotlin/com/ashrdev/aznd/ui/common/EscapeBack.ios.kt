package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

// iOS has no Escape-key back; the edge-swipe back gesture reaches the BackHandlers on its own.
@Composable
actual fun rememberEscapeBack(): (() -> Unit)? = null
