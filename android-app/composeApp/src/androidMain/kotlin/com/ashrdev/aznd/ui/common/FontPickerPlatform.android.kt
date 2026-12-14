package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.theme.AppFonts
import com.ashrdev.aznd.ui.theme.familyOf

@Composable
actual fun rememberFontFamilyLoader(): (FlexFont?) -> FontFamily {
    val context = LocalContext.current
    return { font -> AppFonts.familyOf(font, context) }
}
