package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import com.ashrdev.aznd.ui.common.share.FlexFont

/**
 * The font-family loader the picker uses: makes sure the platform's font files are attached (Android: needs the
 * app context), then gives the family of a font (null is the system default). Call it off the main thread.
 */
@Composable
expect fun rememberFontFamilyLoader(): (FlexFont?) -> FontFamily
