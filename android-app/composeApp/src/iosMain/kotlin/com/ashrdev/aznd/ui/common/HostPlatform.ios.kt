package com.ashrdev.aznd.ui.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.ashrdev.aznd.platform.MainThread
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter

/** The Compose lifecycle follows the app's: ON_PAUSE comes when the app becomes inactive or goes to the background. */
@Composable
actual fun OnHostPause(onPause: () -> Unit) {
    val latest by rememberUpdatedState(onPause)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { latest() }
}

/** Asks iOS for notification permission (the system shows its prompt only the first time). */
@Composable
actual fun rememberNotificationPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    return remember {
        {
            UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge
            ) { granted, _ -> MainThread.post { latest(granted) } }
        }
    }
}

// The window is the whole screen on iPhone; on iPad it can be a split view, so these follow the window, not the display.
@Composable
actual fun displayWidthPx(): Int = LocalWindowInfo.current.containerSize.width

@Composable
actual fun configuredScreenHeightDp(): Int =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value.toInt() }

@Composable
actual fun configuredScreenWidthDp(): Int =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp().value.toInt() }

@Composable
actual fun imeVisible(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

// iOS: iPhone is portrait-only and iPad landscape-only (Info.plist), so the window's shape decides.
actual val alwaysWideLayout: Boolean = false
