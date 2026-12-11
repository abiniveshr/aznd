package com.ashrdev.aznd.ui.common.share

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.ashrdev.aznd.ui.decor.Decor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A small sample poster drawn with [posterStyle] (null: a plain poster that wears [decor]), for the decor editor's preview and
 * the Appearance preview. [decor] is shown even unsaved. Drawn off the main thread into a bitmap; empty until it is ready.
 */
@Composable
internal fun FlexPosterSample(decor: Decor?, dark: Boolean, modifier: Modifier = Modifier, posterStyle: FlexPosterStyle? = null, widthPx: Int = 540) {
    val context = LocalContext.current
    val sample by produceState<StyleEdSample?>(null) { value = runCatching { styleEdLoadSample(context) }.getOrNull() }
    val frame by produceState<StyleEdFrame?>(null, sample, decor, dark, posterStyle) {
        val s = sample ?: return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching {
                val base = posterStyle ?: FlexPosterStyles.blank()
                val ps = if (decor != null) base.copy(decorId = decor.id, insetTop = maxOf(base.insetTop, 56), insetBottom = maxOf(base.insetBottom, 72)) else base
                FlexDecorBridge.draft = decor
                val look0 = flexStyleOf(if (dark) FlexPalettes.Midnight else FlexPalettes.Paper, FlexAspect.PORTRAIT)
                val spec = FlexSpec(ps.theme?.let { look0.withThemeOf(it) } ?: look0, styleEdBlocks(s.content, styleEdDefaultTypes(FlexAspect.PORTRAIT)))
                val fitted = fittedTo(FlexPosterStyles.preview(spec, ps), s.content, s.assets)
                styleEdRender(fitted, ps, s, widthPx)
            }.getOrNull()
        }
    }
    val bmp: ImageBitmap? = frame?.bitmap?.asImageBitmap()
    Box(modifier.fillMaxWidth().aspectRatio(frame?.let { it.bitmap.width.toFloat() / it.bitmap.height } ?: 0.8f)) {
        if (bmp != null) Image(bmp, contentDescription = "Sample poster", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
    }
}
