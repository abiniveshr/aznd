package com.ashrdev.aznd.ui.common.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.platform.ConcurrentMap
import com.ashrdev.aznd.platform.currentAppServices
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Typeface

// iOS typefaces for FlexFont: the system families by name (the iOS font set), the bundled font files from their bytes.

actual object FlexFonts {
    private val cache = ConcurrentMap<String, Typeface>()
    private val system = ConcurrentMap<Int, Typeface>()

    private fun systemFamily(font: FlexFont, bold: Boolean): Typeface? {
        val style = if (bold) FontStyle.BOLD else FontStyle.NORMAL
        val names = when (font) {
            FlexFont.SANS -> listOf("Helvetica Neue", "Helvetica")
            FlexFont.CONDENSED -> listOf("Avenir Next Condensed", "Helvetica Neue")
            FlexFont.SERIF -> listOf("Georgia", "Times New Roman")
            FlexFont.MONO -> listOf("Menlo", "Courier New")
            FlexFont.HEAVY -> listOf("Helvetica Neue", "Helvetica")
            FlexFont.LIGHT -> listOf("Helvetica Neue", "Helvetica")
            else -> return null
        }
        for (n in names) FontMgr.default.matchFamilyStyle(n, if (font == FlexFont.HEAVY) FontStyle.BOLD else style)?.let { return it }
        return FontMgr.default.matchFamilyStyle(null, style)
    }

    internal actual fun face(font: FlexFont, bold: Boolean): FlexTypeface {
        if (font.asset == null) {
            val key = font.ordinal * 2 + (if (bold) 1 else 0)
            system[key]?.let { return it }
            return (systemFamily(font, bold) ?: defaultFlexTypeface()).also { system[key] = it }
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
