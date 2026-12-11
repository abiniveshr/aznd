package com.ashrdev.aznd.ui.common.share

import android.util.LruCache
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What a sample poster is drawn from; the key of the small cache, so a page that shows many samples draws each once. */
private data class SampleKey(
    val decor: Decor?, val dark: Boolean, val posterStyle: FlexPosterStyle?, val stamp: Long,
    val widthPx: Int, val types: Set<FlexBlockType>?, val aspect: FlexAspect
)

private val sampleCache = LruCache<SampleKey, StyleEdFrame>(48)

/** One sample is drawn at a time (the painter and the draft decor are shared state). */
private val sampleGate = Mutex()

/**
 * A small sample poster drawn with [posterStyle] (null: a plain poster that wears [decor]), for the decor editor's preview, the
 * Appearance preview and the Flex style pages. [decor] is shown even unsaved. [types] limits the sample to some card types (one
 * module's sample) and [aspect] is its shape. [sample] is the loaded content when the caller shows many (else loaded here).
 * Drawn off the main thread into a bitmap; empty until it is ready.
 */
@Composable
internal fun FlexPosterSample(
    decor: Decor?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    posterStyle: FlexPosterStyle? = null,
    widthPx: Int = 540,
    types: Set<FlexBlockType>? = null,
    aspect: FlexAspect = FlexAspect.PORTRAIT,
    sample: StyleEdSample? = null
) {
    val context = LocalContext.current
    val own by produceState<StyleEdSample?>(null, sample == null) {
        if (sample == null) value = runCatching { styleEdLoadSample(context) }.getOrNull()
    }
    val shown = sample ?: own
    val frame by produceState<StyleEdFrame?>(null, shown, decor, dark, posterStyle, widthPx, types, aspect) {
        val s = shown ?: return@produceState
        val base = posterStyle ?: FlexPosterStyles.blank()
        val key = SampleKey(decor, dark, posterStyle?.copy(history = emptyList()), FlexPosterStyles.stamp(posterStyle?.id), widthPx, types, aspect)
        value = sampleCache.get(key) ?: withContext(Dispatchers.Default) {
            sampleGate.withLock {
                runCatching {
                    val ps = if (decor != null) base.copy(decorId = decor.id, insetTop = maxOf(base.insetTop, 56), insetBottom = maxOf(base.insetBottom, 72)) else base
                    FlexDecorBridge.draft = decor
                    val look0 = flexStyleOf(if (dark) FlexPalettes.Midnight else FlexPalettes.Paper, aspect)
                    val spec = FlexSpec(ps.theme?.let { look0.withThemeOf(it) } ?: look0, styleEdBlocks(s.content, types ?: styleEdDefaultTypes(aspect)))
                    val fitted = fittedTo(FlexPosterStyles.preview(spec, ps), s.content, s.assets)
                    styleEdRender(fitted, ps, s, widthPx)
                }.getOrNull()?.also { sampleCache.put(key, it) }
            }
        }
    }
    val bmp: ImageBitmap? = frame?.bitmap?.asImageBitmap()
    Box(modifier.fillMaxWidth().aspectRatio(frame?.let { it.bitmap.width.toFloat() / it.bitmap.height } ?: 0.8f)) {
        if (bmp != null) Image(bmp, contentDescription = "Sample poster", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
    }
}
