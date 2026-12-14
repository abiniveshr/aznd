package com.ashrdev.aznd.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

// Desktop: P5 (no wallpaper colours).
actual val dynamicColorSupported: Boolean get() = false

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? = null

actual val advancedBlendSupported: Boolean get() = true

actual val layerBlurSupported: Boolean get() = true
