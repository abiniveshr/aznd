package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.platform.currentAppServices
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Typeface
import java.util.concurrent.ConcurrentHashMap

// Desktop typefaces for FlexFont: the system families by name, the bundled font files (composeResources/files/fonts) from their bytes.

actual object FlexFonts {
    private val cache = ConcurrentHashMap<String, Typeface>()
    private val system = ConcurrentHashMap<Int, Typeface>()

    private fun systemFamily(font: FlexFont, bold: Boolean): Typeface? {
        val style = if (bold) FontStyle.BOLD else FontStyle.NORMAL
        val names = when (font) {
            FlexFont.SANS -> listOf("sans-serif", "Sans", "DejaVu Sans")
            FlexFont.CONDENSED -> listOf("Sans Condensed", "DejaVu Sans Condensed", "sans-serif")
            FlexFont.SERIF -> listOf("serif", "DejaVu Serif")
            FlexFont.MONO -> listOf("monospace", "DejaVu Sans Mono")
            FlexFont.HEAVY -> listOf("sans-serif", "Sans")
            FlexFont.LIGHT -> listOf("sans-serif", "Sans")
            else -> return null
        }
        for (n in names) FontMgr.default.matchFamilyStyle(n, if (font == FlexFont.HEAVY) FontStyle.BOLD else style)?.let { return it }
        return FontMgr.default.matchFamilyStyle(null, style)
    }

    internal actual fun face(font: FlexFont, bold: Boolean): FlexTypeface {
        if (font.asset == null) {
            return system.getOrPut(font.ordinal * 2 + (if (bold) 1 else 0)) { systemFamily(font, bold) ?: defaultFlexTypeface() }
        }
        return load(font, bold) ?: face(FlexFont.SANS, bold)
    }

    internal actual fun load(font: FlexFont, bold: Boolean): FlexTypeface? {
        val path = (if (bold) font.boldAsset else null) ?: font.asset ?: return null
        val key = "$path|$bold"
        cache[key]?.let { return it }
        val face = runCatching {
            val base = FontMgr.default.makeFromData(Data.makeFromBytes(AppAssets.readBytes(path))) ?: return null
            if (font.variable) base.makeClone(FontVariation("wght", if (bold) 700f else 400f)) else base
        }.getOrNull() ?: return null
        cache[key] = face
        return face
    }
}

@Composable
actual fun rememberFlexEnv() {
    val services = currentAppServices()
    remember(services) { if (FlexEnv.services == null) FlexEnv.services = services }
}
