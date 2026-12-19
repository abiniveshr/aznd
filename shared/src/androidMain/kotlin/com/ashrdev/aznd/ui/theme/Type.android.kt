package com.ashrdev.aznd.ui.theme

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ashrdev.aznd.platform.androidAssetPath
import com.ashrdev.aznd.ui.common.share.FlexFont
import com.ashrdev.aznd.ui.common.share.FlexFonts
import java.util.concurrent.ConcurrentHashMap
import com.ashrdev.aznd.ui.common.share.face

private val cache = ConcurrentHashMap<FlexFont, FontFamily>()

/** [AppFonts.familyOf] for a caller that has a [context]: makes sure the font assets are attached first. */
fun AppFonts.familyOf(font: FlexFont?, context: Context): FontFamily {
    if (font != null) FlexFonts.attach(context)
    return familyOf(font)
}

actual fun platformFontFamily(fontName: String, asset: String?, boldAsset: String?): FontFamily {
    val font = FlexFont.valueOf(fontName)
    cache[font]?.let { return it }
    val context = FlexFonts.appContext ?: return FontFamily.Default
    val family = runCatching { build(font, context) }.getOrNull() ?: FontFamily.Default
    // Not kept when it fell back, so a later try (assets attached by then) can still succeed.
    if (family != FontFamily.Default) cache[font] = family
    return family
}

private fun build(font: FlexFont, context: Context): FontFamily {
    when (font) {
        FlexFont.SANS -> return FontFamily.SansSerif
        FlexFont.SERIF -> return FontFamily.Serif
        FlexFont.MONO -> return FontFamily.Monospace
        else -> Unit
    }
    val bold = font.boldAsset
    val asset = font.asset
    // Real regular and bold files, when both are there and load.
    if (asset != null && bold != null && FlexFonts.load(font, false) != null && FlexFonts.load(font, true) != null) {
        val assets = context.applicationContext.assets
        return FontFamily(
            Font(androidAssetPath(asset), assets, FontWeight.Normal),
            Font(androidAssetPath(bold), assets, FontWeight.Bold)
        )
    }
    // One face for every weight; FlexFont falls back to Sans itself when a file is missing.
    return FontFamily(androidx.compose.ui.text.font.Typeface(font.face(false)))
}
