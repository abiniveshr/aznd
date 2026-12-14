package com.ashrdev.aznd.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

actual val dynamicColorSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
actual fun dynamicColorScheme(dark: Boolean): ColorScheme? {
    val context = LocalContext.current
    return remember(dark, context) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
}

actual val advancedBlendSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

actual val layerBlurSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
