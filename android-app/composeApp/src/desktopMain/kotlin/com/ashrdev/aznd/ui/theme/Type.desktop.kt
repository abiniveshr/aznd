package com.ashrdev.aznd.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.ashrdev.aznd.platform.AppAssets

private val cache = HashMap<String, FontFamily>()

// Desktop: P5 (system faces map to the generic families; bundled files are read from the app's resources).
actual fun platformFontFamily(fontName: String, asset: String?, boldAsset: String?): FontFamily {
    cache[fontName]?.let { return it }
    val family = when (fontName) {
        "SANS" -> FontFamily.SansSerif
        "SERIF" -> FontFamily.Serif
        "MONO" -> FontFamily.Monospace
        else -> runCatching {
            if (asset == null) FontFamily.Default
            else if (boldAsset != null) FontFamily(
                Font(asset, AppAssets.readBytes(asset), FontWeight.Normal),
                Font(boldAsset, AppAssets.readBytes(boldAsset), FontWeight.Bold)
            ) else FontFamily(Font(asset, AppAssets.readBytes(asset), FontWeight.Normal))
        }.getOrNull() ?: FontFamily.Default
    }
    if (family != FontFamily.Default) cache[fontName] = family
    return family
}
