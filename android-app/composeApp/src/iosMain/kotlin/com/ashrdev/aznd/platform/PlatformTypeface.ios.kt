package com.ashrdev.aznd.platform

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.skia.Typeface

actual fun FontFamily.Resolver.platformTypeface(family: FontFamily?, weight: FontWeight, style: FontStyle, synthesis: FontSynthesis): Any? =
    runCatching { resolve(family, weight, style, synthesis).value as? Typeface }.getOrNull()
