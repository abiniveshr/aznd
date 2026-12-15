package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable

/** While in the composition, runs [onPause] each time the app's window goes to the background (Android: the activity's ON_PAUSE). */
@Composable
expect fun OnHostPause(onPause: () -> Unit)

/**
 * Asks for the permission to post notifications when the person has not allowed it yet; [onResult] gets the answer.
 * Returns the function that asks (it does nothing where no permission is needed or it is already granted).
 */
@Composable
expect fun rememberNotificationPermissionRequest(onResult: (granted: Boolean) -> Unit = {}): () -> Unit

/** The width of the display in pixels (Android: displayMetrics.widthPixels). */
@Composable
expect fun displayWidthPx(): Int

/** The height of the window area in dp as the system configuration reports it (Android: screenHeightDp). */
@Composable
expect fun configuredScreenHeightDp(): Int

/** The width of the window area in dp as the system configuration reports it (Android: screenWidthDp). */
@Composable
expect fun configuredScreenWidthDp(): Int

/** Whether the on-screen keyboard is showing (Android: WindowInsets.isImeVisible). */
@Composable
expect fun imeVisible(): Boolean

/** Whether this platform always uses the wide (landscape) layout whatever the window's shape (desktop). */
expect val alwaysWideLayout: Boolean
