package com.ashrdev.aznd.ui.theme

import androidx.compose.runtime.Composable
import platform.UIKit.UIScreen
import platform.UIKit.UIUserInterfaceStyle

// iOS: no backdrop picture behind the Applying card.
@Composable
actual fun rememberBackdropCapture(): BackdropCapture = object : BackdropCapture {
    override fun capture(): Any? = null
    override suspend fun blur(shot: Any): androidx.compose.ui.graphics.ImageBitmap? = null
}

/** What the bakes ask of iOS: the system's dark appearance; no wallpaper colours. */
object IosBakePlatform : BakePlatform {
    override fun systemDark(): Boolean = UIScreen.mainScreen.traitCollection.userInterfaceStyle == UIUserInterfaceStyle.UIUserInterfaceStyleDark
    override fun dynamicCardArgb(dark: Boolean): Int? = null
}
