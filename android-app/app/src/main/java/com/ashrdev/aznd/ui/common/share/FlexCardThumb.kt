package com.ashrdev.aznd.ui.common.share

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Small rendered previews of a card (the look carousel of a card's Style tab, the tiles of the Add page).
// ---------------------------------------------------------------------------------------------

/** How a small preview is drawn: its longer side in pixels (about 96 dp on a phone, a little more for sharpness). */
private const val THUMB_MAX_PX = 320

/** The pictures a preview loads are small: a background and card pictures need no more than this. */
private const val THUMB_BACKGROUND_PX = 480
private const val THUMB_IMAGE_PX = 240

/** What the cache of finished previews may hold, in bytes. */
private const val THUMB_CACHE_BYTES = 12 * 1024 * 1024

/**
 * The spec to draw a small preview of [blocks] (usually the one card) in the look of [style]: the poster's look, but sized
 * to the card ([FlexAspect.FREE]), tiled, without watermark. Each card is on, outside any container, and without the
 * position fields (a free-mode box, its group, the overlay and cell placement), so two cards that differ only in where they
 * sit share one preview in the cache.
 */
internal fun flexThumbSpec(style: FlexStyle, blocks: List<FlexBlock>): FlexSpec = FlexSpec(
    style = style.copy(aspect = FlexAspect.FREE, layoutMode = FlexLayoutMode.SPLIT, watermark = false),
    blocks = blocks.map {
        it.copy(
            enabled = true, parent = 0, group = 0, overlay = false, cellY = -1f,
            freeX = 0f, freeY = 0f, freeW = 0f, freeH = 0f
        )
    }
)

/** [flexThumbSpec] for one card. */
internal fun flexThumbSpec(style: FlexStyle, block: FlexBlock): FlexSpec = flexThumbSpec(style, listOf(block))

/** Where a preview stands: still being drawn, drawn, or not drawable (the caller shows its own stand-in then). */
internal sealed interface FlexThumb {
    object Loading : FlexThumb
    class Ready(val image: ImageBitmap) : FlexThumb
    object Failed : FlexThumb
}

/** What a preview is looked up by: the card(s) and look as [flexThumbSpec] made them, and the content they are drawn with. */
private data class FlexThumbKey(val spec: FlexSpec, val content: FlexContent)

/** Draws the previews one at a time off the main thread and keeps the finished ones (see [rememberFlexCardThumb]). */
private object FlexThumbs {
    private val cache = object : LruCache<FlexThumbKey, Bitmap>(THUMB_CACHE_BYTES) {
        override fun sizeOf(key: FlexThumbKey, value: Bitmap): Int = value.byteCount
    }

    /** One preview is drawn at a time: the painter is shared, and a page of previews should not take every core. */
    private val lock = Mutex()

    fun peek(key: FlexThumbKey): Bitmap? = cache.get(key)

    /** The preview of [key], from the cache or drawn now; null when it could not be drawn. */
    suspend fun load(context: android.content.Context, key: FlexThumbKey): Bitmap? = withContext(Dispatchers.Default) {
        lock.withLock {
            cache.get(key) ?: try {
                val assets = loadFlexAssets(context, key.spec, key.content, THUMB_BACKGROUND_PX, THUMB_IMAGE_PX)
                val plan = FlexPainter.plan(key.spec, key.content, assets)
                val longer = max(plan.width, plan.height).coerceAtLeast(1f)
                val short = (min(plan.width, plan.height) * THUMB_MAX_PX / longer).roundToInt().coerceAtLeast(1)
                FlexExport.render(key.spec, key.content, assets, short = short, plan = plan).also { cache.put(key, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
        }
    }
}

/**
 * The small preview of [spec] (made with [flexThumbSpec]) drawn with [content]: [FlexThumb.Loading] first, then the picture
 * or [FlexThumb.Failed]. Drawn off the main thread by the same painter as the poster and kept by (cards, look, content), so
 * a look that was drawn before shows at once.
 */
@Composable
internal fun rememberFlexCardThumb(spec: FlexSpec, content: FlexContent): FlexThumb {
    val context = LocalContext.current.applicationContext
    val key = remember(spec, content) { FlexThumbKey(spec, content) }
    val state by produceState<FlexThumb>(
        initialValue = FlexThumbs.peek(key)?.let { FlexThumb.Ready(it.asImageBitmap()) } ?: FlexThumb.Loading,
        key1 = key
    ) {
        val bitmap = FlexThumbs.peek(key) ?: FlexThumbs.load(context, key)
        value = if (bitmap != null) FlexThumb.Ready(bitmap.asImageBitmap()) else FlexThumb.Failed
    }
    return state
}

/**
 * A small rendered preview of [spec] with [content] (see [flexThumbSpec]): a quiet box while it is drawn, the card once it
 * is, and [fallback] (nothing by default) when it cannot be drawn. 96 dp square unless [modifier] says otherwise; the card
 * is shown whole, centred in it.
 */
@Composable
internal fun FlexCardThumb(
    spec: FlexSpec,
    content: FlexContent,
    modifier: Modifier = Modifier.size(96.dp),
    fallback: @Composable BoxScope.() -> Unit = {}
) {
    FlexThumbBox(rememberFlexCardThumb(spec, content), modifier, fallback)
}

/** [FlexCardThumb] for a caller that already holds the [thumb] (from [rememberFlexCardThumb]) and wants to react to it, say to swap in another control when it failed. */
@Composable
internal fun FlexThumbBox(
    thumb: FlexThumb,
    modifier: Modifier = Modifier.size(96.dp),
    fallback: @Composable BoxScope.() -> Unit = {}
) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        when (thumb) {
            is FlexThumb.Ready -> Image(
                bitmap = thumb.image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            FlexThumb.Loading -> Unit
            FlexThumb.Failed -> fallback()
        }
    }
}
