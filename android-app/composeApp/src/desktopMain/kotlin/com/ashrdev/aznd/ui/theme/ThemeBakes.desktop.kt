package com.ashrdev.aznd.ui.theme

import androidx.compose.runtime.Composable

// Desktop: P5 (no backdrop picture behind the Applying card).
@Composable
actual fun rememberBackdropCapture(): BackdropCapture = object : BackdropCapture {
    override fun capture(): Any? = null
    override suspend fun blur(shot: Any): androidx.compose.ui.graphics.ImageBitmap? = null
}

/** What the bakes ask of the desktop: no system dark mode to follow yet, no wallpaper colours. */
object DesktopBakePlatform : BakePlatform {
    override fun systemDark(): Boolean = false
    override fun dynamicCardArgb(dark: Boolean): Int? = null
}
