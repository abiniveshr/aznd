package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import com.ashrdev.aznd.ui.streaks.StreakViewModel
import com.ashrdev.aznd.ui.workout.WorkoutViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Prepared starts: a template of a screen share worked out ahead of time, so the quick-share screen can page to it smoothly.
// ---------------------------------------------------------------------------------------------

/** The short side the pre-rendered pictures are drawn at: about the width of a phone screen. */
private const val PREPARED_SHORT = 720

/** What the cache of prepared starts may hold, in bytes of their pictures. */
private const val PREPARED_CACHE_BYTES = 32 * 1024 * 1024

/**
 * A template of a screen share, ready for the Use screen: [preset] holds the spec as the editor starts from it (filled for the item, in
 * the size asked for and already fitted, so the editor needs no fit of its own), [bindings] the data it starts with, [blueprint] the preset's
 * stored spec, [content] the data loaded for it and [bitmap] the poster drawn from them (what the quick screen shows for it before
 * it is the live poster).
 */
internal class FlexPrepared(
    val preset: FlexCardPreset,
    val bindings: FlexBindings,
    val blueprint: FlexSpec,
    val content: FlexContent,
    val bitmap: Bitmap
)

/** What a prepared start is looked up by: the template as stored, the size it is shown in, the share and the look of its poster style. */
private data class PreparedKey(
    val presetId: Long,
    val spec: FlexSpec,
    val aspect: FlexAspect?,
    val share: FlexShareContext,
    val posterStyleStamp: Long
)

private val preparedCache = object : LruCache<PreparedKey, FlexPrepared>(PREPARED_CACHE_BYTES) {
    override fun sizeOf(key: PreparedKey, value: FlexPrepared): Int = value.bitmap.byteCount
}

/** One start is worked out at a time: each loads pictures and runs the painter, and a swipe should not start many at once. */
private val preparedLock = Mutex()

private fun keyOf(preset: FlexCardPreset, share: FlexShareContext, aspect: FlexAspect?) =
    PreparedKey(preset.id, preset.spec, aspect, share, FlexPosterStyles.stamp(preset.spec.style.posterStyleId))

/** The prepared start of [preset] for [share] in [aspect] if it is already worked out (no work done), else null. */
internal fun flexPeekPrepared(preset: FlexCardPreset, share: FlexShareContext, aspect: FlexAspect?): FlexPrepared? =
    preparedCache.get(keyOf(preset, share, aspect))

/**
 * Works out (or takes from the cache) the start of [preset] for a share from a screen: the share's data put in
 * ([prepareScreenShare]), the size [aspect] when given, the data loaded ([loadBoundContent]), the layout fitted the way the editor
 * fits a card when it opens ([fittedTo]) and the poster drawn at screen size. Null when it could not be made. Runs off the main thread.
 */
internal suspend fun flexPrepareStart(
    context: Context,
    preset: FlexCardPreset,
    share: FlexShareContext,
    aspect: FlexAspect?,
    library: FlexLibrary,
    workout: WorkoutViewModel,
    streaks: StreakViewModel
): FlexPrepared? = withContext(Dispatchers.Default) {
    val key = keyOf(preset, share, aspect)
    preparedCache.get(key)?.let { return@withContext it }
    preparedLock.withLock {
        preparedCache.get(key) ?: try {
            val shared = prepareScreenShare(context, preset.spec, share, library, workout, streaks)
            val sized = if (aspect != null) shared.spec.copy(style = shared.spec.style.copy(aspect = aspect)) else shared.spec
            val base = sized.reconciled()
            val content = loadBoundContent(context, base, shared.bindings, library, workout, streaks, shareDay = share.anchorDay())
            val drawn = base.bound(shared.bindings)
            val assets = loadFlexAssets(context, drawn, content)
            val fitted = fittedTo(drawn, content, assets)
            val start = rebaseSpec(fitted, drawn, base).reconciled()
            val bitmap = FlexExport.render(fitted, content, assets, short = PREPARED_SHORT)
            FlexPrepared(preset.copy(spec = start), shared.bindings, preset.spec, content, bitmap).also { preparedCache.put(key, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }
    }
}
