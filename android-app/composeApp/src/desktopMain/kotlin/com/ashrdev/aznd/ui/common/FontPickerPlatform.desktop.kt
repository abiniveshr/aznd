package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.theme.AppFonts

// Desktop: P5 (bundled fonts need no attaching step).
@Composable
actual fun rememberFontFamilyLoader(): (FlexFont?) -> FontFamily = { font -> AppFonts.familyOf(font) }
