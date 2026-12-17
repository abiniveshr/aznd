package com.ashrdev.aznd.platform

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.skia.Typeface

actual fun FontFamily.Resolver.platformTypeface(family: FontFamily?, weight: FontWeight, style: FontStyle, synthesis: FontSynthesis): Any? =
    runCatching {
        // Compose Desktop resolves to its own wrapper (androidx.compose.ui.text.platform.Typeface) around the Skia typeface.
        val resolved = resolve(family, weight, style, synthesis).value
        when (resolved) {
            is Typeface -> resolved
            null -> null
            // The wrapper's getter is named differently between Compose versions.
            else -> listOf("getNativeTypeface", "getTypeface").firstNotNullOfOrNull { getter ->
                runCatching { resolved.javaClass.getMethod(getter).invoke(resolved) as? Typeface }.getOrNull()
            }
        }
    }.getOrNull()
