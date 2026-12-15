package com.ashrdev.aznd.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/** True where the system can supply wallpaper-based ("dynamic") colours (Android 12+). */
expect val dynamicColorSupported: Boolean

/** The system's dynamic colour scheme, or null where there is none. Only called when [dynamicColorSupported]. */
@Composable
expect fun dynamicColorScheme(dark: Boolean): ColorScheme?

/** True where the extra blend modes (soft light, hard light, dodge, burn) draw as they should (Android 10+). */
expect val advancedBlendSupported: Boolean

/** True where a layer can be blurred (Android 12+). */
expect val layerBlurSupported: Boolean

/** Takes a blurred picture of the screen behind the Applying card. */
interface BackdropCapture {
    /** The screen as it is now (main thread), or null; passed on to [blur]. */
    fun capture(): Any?

    /** The blurred [shot], made off the main thread. */
    suspend fun blur(shot: Any): ImageBitmap?
}

@Composable
expect fun rememberBackdropCapture(): BackdropCapture

/**
 * The family of a bundled font, by its FlexFont name and bundled file paths (null for a system font); kept once built.
 * A font that cannot load gives [androidx.compose.ui.text.font.FontFamily.Default].
 */
expect fun platformFontFamily(fontName: String, asset: String?, boldAsset: String?): androidx.compose.ui.text.font.FontFamily
