package com.ashrdev.aznd.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.common.share.FlexFonts
import com.ashrdev.aznd.ui.common.share.rememberFlexEnv

@Composable
actual fun rememberDashFontFamily(font: FlexFont): FontFamily? {
    rememberFlexEnv()
    return remember(font) { FlexFonts.load(font, false)?.let { FontFamily(Typeface(it)) } }
}
