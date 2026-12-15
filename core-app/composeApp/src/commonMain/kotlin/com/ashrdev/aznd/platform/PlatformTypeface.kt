package com.ashrdev.aznd.platform

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight

/**
 * The platform's own typeface object for a font ([android.graphics.Typeface] on Android, a Skia Typeface on desktop), or
 * null when it cannot be had. For code that draws or measures text below Compose's text layer.
 */
expect fun FontFamily.Resolver.platformTypeface(family: FontFamily?, weight: FontWeight, style: FontStyle, synthesis: FontSynthesis): Any?
