package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The sample content of every style picture and of the style editor: each text is the name of what it is (title "Title", kicker
 * "Kicker", list items "List item", stat labels "Label", values "Value", the note "Body text"), made from [base] (the
 * ordinary sample, so graphs, calendars and photos keep their pictures). Lists have 2 or 3 items, stats 3. Hero numbers are
 * the placeholder 123. Text the painter builds itself (a set line "20 kg x 10", "Longest run: ...", the date of a lift) stays
 * as it is; the workout plan card's detail texts are literally "Detail".
 */
internal fun flexTitleSampleContent(base: FlexContent): FlexContent = base.copy(
    kicker = "Kicker",
    title = "Title",
    subtitle = "Subtitle",
    dateText = "Date",
    streaks = listOf(
        FlexStreakItem(1L, "List item", 123, 0),
        FlexStreakItem(2L, "List item", 123, 0),
        FlexStreakItem(3L, "List item", 123, 0)
    ),
    lifts = listOf(
        FlexLiftItem("List item", 123.0, 1, null, 123.0, System.currentTimeMillis()),
        FlexLiftItem("List item", 123.0, 1, null, 123.0, System.currentTimeMillis()),
        FlexLiftItem("List item", 123.0, 1, null, 123.0, System.currentTimeMillis())
    ),
    exercises = listOf(
        FlexExerciseItem("List item", listOf(FlexSetLine(20.0, 10), FlexSetLine(20.0, 8)), bestIndex = 0),
        FlexExerciseItem("List item", listOf(FlexSetLine(20.0, 10), FlexSetLine(20.0, 8)), bestIndex = 0)
    ),
    workoutPlan = listOf(
        FlexWorkoutPlanItem("List item", 3, "Detail", "Detail"),
        FlexWorkoutPlanItem("List item", 3, "Detail", "Detail"),
        FlexWorkoutPlanItem("List item", 3, "Detail", "Detail")
    ),
    stats = listOf(
        FlexStat("Label", "Value"),
        FlexStat("Label", "Value"),
        FlexStat("Label", "Value")
    ),
    dayNote = "Body text",
    parts = emptyMap()
)

/**
 * The pictures of a style: a sample poster (a title, stats, list items and a note with the watermark, all in the title-only sample of
 * [flexTitleSampleContent], on the Midnight look, or on the look given) drawn in the style, or without one ([posterStyleId] null = Plain).
 * Shared by the Styles page and the Style row of the Style tool.
 * Drawn one at a time on Dispatchers.Default; a small cache by (poster style, when it was saved, what the poster style's runtime says, size)
 * keeps the last few, so a screenful scrolls without drawing again.
 */
internal object FlexStyleThumbs {
    /** The size of a Styles page picture (its shorter side, pixels). */
    const val LIST_SHORT = 320

    /** The size of a Style chip picture. */
    const val CHIP_SHORT = 160

    private data class Key(val posterStyleId: String?, val updatedAt: Long, val stamp: Long, val short: Int, val look: FlexStyle?)

    private val cache = LruCache<Key, Bitmap>(24)
    private val gate = Mutex()

    /**
     * The picture, or null when it could not be drawn. [updatedAt] is the poster style's own, so a saved change draws again. A chip
     * reuses a bigger picture of the same poster style when there is one. Cancels while it waits for its turn.
     */
    suspend fun get(context: Context, posterStyleId: String?, updatedAt: Long, short: Int, look: FlexStyle? = null): Bitmap? =
        withContext(Dispatchers.Default) {
            gate.withLock {
                val stamp = FlexPosterStyles.stamp(posterStyleId)
                val shown = look?.let { lookOf(it) }
                val key = Key(posterStyleId, updatedAt, stamp, short, shown)
                cache.get(key)?.let { return@withLock it }
                if (short < LIST_SHORT) cache.get(Key(posterStyleId, updatedAt, stamp, LIST_SHORT, shown))?.let { return@withLock it }
                val bitmap = runCatching { render(context.applicationContext, posterStyleId, short, shown) }.getOrNull()
                if (bitmap != null) cache.put(key, bitmap)
                bitmap
            }
        }

    /**
     * The part of a poster's style a sample shows: its colours, background, panels and font scale, in the portrait shape, with a
     * photo background drawn as its gradient (a sample never loads the person's photo). The key of the cache, so a changed look draws again.
     */
    fun lookOf(st: FlexStyle): FlexStyle = st.copy(
        aspect = FlexAspect.PORTRAIT,
        bgMode = if (st.bgMode == FlexBgMode.PHOTO) FlexBgMode.GRADIENT else st.bgMode,
        photoUri = null,
        layoutMode = FlexLayoutMode.SPLIT,
        moduleScale = FLEX_MODULE_DEFAULT,
        moduleScaleSet = false,
        font = FlexFont.SANS,
        watermark = true,
        watermarkText = "aznd",
        posterStyleId = null
    )

    private suspend fun render(context: Context, posterStyleId: String?, short: Int, look: FlexStyle?): Bitmap {
        val content = flexTitleSampleContent(FlexSampleContent.forSubject(FlexSampleContent.load(context), FlexPreset.SESSION))
        val spec = sampleSpec(content, posterStyleId, look)
        val assets = loadFlexAssets(context, spec, content, backgroundMax = 240, imageMax = 200)
        return FlexExport.render(fittedTo(spec, content, assets), content, assets, short = short)
    }

    /** A poster that shows the text roles a style changes: title, stats, list items and details, body and the watermark. */
    private fun sampleSpec(content: FlexContent, posterStyleId: String?, look: FlexStyle?): FlexSpec {
        val wanted = listOf(
            FlexBlock(id = 0, type = FlexBlockType.HEADER),
            FlexBlock(id = 0, type = FlexBlockType.WORKOUT_STATS, stat = FlexWorkoutStat.SESSION, flag = false),
            FlexBlock(id = 0, type = FlexBlockType.WORKOUT_PLAN, limit = 2),
            FlexBlock(id = 0, type = FlexBlockType.TEXT, text = "Body text")
        ).filter { content.has(it.type) }
        val blocks = wanted.mapIndexed { i, b -> b.copy(id = i + 1) }
        val style = (look ?: flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT))
            .copy(posterStyleId = posterStyleId, watermark = true, watermarkText = "aznd")
        return FlexSpec(style, blocks)
    }
}

/**
 * A style's sample poster ([posterStyle] null = Plain) on a flat box until it is drawn. A style with its own theme shows it (on the
 * look given, else on the Midnight sample); one without shows [look], the poster's colours. Plain always shows the Midnight sample,
 * whatever [look] is, so it does not copy the colours of a theme the poster took.
 */
@Composable
internal fun FlexStyleThumb(posterStyle: FlexPosterStyle?, short: Int, modifier: Modifier, look: FlexStyle? = null) {
    val context = LocalContext.current
    val id = posterStyle?.id
    val stamp = posterStyle?.updatedAt ?: 0L
    // Keyed by the look the sample shows, not the whole style, so a slider that does not change it draws nothing.
    val theme = posterStyle?.theme
    // Plain (no poster style) ignores the look: null here makes the picture the Midnight sample, and a fixed key.
    val shown = if (posterStyle == null) null else
        (if (theme != null) (look ?: flexStyleOf(FlexPalettes.Midnight, FlexAspect.PORTRAIT)).withThemeOf(theme) else look)
            ?.let { FlexStyleThumbs.lookOf(it) }
    val bitmap by produceState<Bitmap?>(null, id, stamp, short, shown) {
        value = FlexStyleThumbs.get(context, id, stamp, short, shown)
    }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** One choice of the Style tool's row: the style's picture with its name, ringed when [selected]. [posterStyle] null = Plain. */
@Composable
internal fun FlexStyleChip(label: String, posterStyle: FlexPosterStyle?, selected: Boolean, look: FlexStyle?, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FlexStyleThumb(
            posterStyle,
            FlexStyleThumbs.CHIP_SHORT,
            Modifier
                .size(width = 52.dp, height = 64.dp)
                .border(if (selected) 2.dp else 1.dp, ring, MaterialTheme.shapes.small),
            look
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(60.dp)
        )
    }
}
