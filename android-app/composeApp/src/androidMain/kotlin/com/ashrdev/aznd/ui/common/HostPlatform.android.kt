package com.ashrdev.aznd.ui.common

import android.content.ContextWrapper
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.ashrdev.aznd.reminders.rememberNotificationPermission

@Composable
actual fun OnHostPause(onPause: () -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onPause)
    DisposableEffect(context) {
        val owner = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<LifecycleOwner>()
            .firstOrNull()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) latest()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
}

@Composable
actual fun rememberNotificationPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit =
    rememberNotificationPermission(onResult)

@Composable
actual fun displayWidthPx(): Int = LocalContext.current.resources.displayMetrics.widthPixels

@Composable
actual fun configuredScreenHeightDp(): Int = LocalConfiguration.current.screenHeightDp

@Composable
actual fun configuredScreenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun imeVisible(): Boolean = WindowInsets.isImeVisible

// Android: phones are locked to portrait and tablets to landscape (MainActivity), so the window's shape decides.
actual val alwaysWideLayout: Boolean = false
