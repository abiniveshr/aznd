package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

// Desktop: window focus events, real window sizes.
@Composable
actual fun OnHostPause(onPause: () -> Unit) {}

@Composable
actual fun rememberNotificationPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit = {}

@Composable
actual fun displayWidthPx(): Int = LocalWindowInfo.current.containerSize.width

@Composable
actual fun configuredScreenHeightDp(): Int =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value.toInt() }

@Composable
actual fun configuredScreenWidthDp(): Int =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp().value.toInt() }

// Desktop: there is no on-screen keyboard.
@Composable
actual fun imeVisible(): Boolean = false

// Desktop: always the landscape layout, even in a narrow or tall window (tiling window managers).
actual val alwaysWideLayout: Boolean = true
