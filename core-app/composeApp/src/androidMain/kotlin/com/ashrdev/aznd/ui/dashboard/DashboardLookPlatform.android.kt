package com.ashrdev.aznd.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.common.share.FlexFonts

@Composable
actual fun rememberDashFontFamily(font: FlexFont): FontFamily? {
    val context = LocalContext.current
    return remember(font) {
        FlexFonts.attach(context)
        FlexFonts.load(font, false)?.let { FontFamily(androidx.compose.ui.text.font.Typeface(it)) }
    }
}
