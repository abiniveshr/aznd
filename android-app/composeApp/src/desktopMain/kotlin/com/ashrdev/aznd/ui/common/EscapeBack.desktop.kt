package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

// Compose Desktop sends Escape to its BackHandlers (and so to the NavHost) itself.
@Composable
actual fun rememberEscapeBack(): (() -> Unit)? = null
