package com.ashrdev.aznd.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

// iOS has no wallpaper-based colours; Skia draws every blend mode and layer blur.
actual val dynamicColorSupported: Boolean get() = false

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? = null

actual val advancedBlendSupported: Boolean get() = true

actual val layerBlurSupported: Boolean get() = true
