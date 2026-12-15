package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.AColor
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.encodeJpeg
import com.ashrdev.aznd.platform.encodePng
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.nowMillis
import kotlin.math.roundToInt

/** The file formats a poster can be exported as. */
enum class FlexImageFormat(val label: String, val extension: String, val mime: String) {
    PNG("PNG", "png", "image/png"),
    JPG("JPG", "jpg", "image/jpeg")
}

/** The sizes a poster can be exported at, as the length of its shorter side in pixels. */
val FLEX_EXPORT_SIZES = listOf(1080, 1440, 2160)

/** Turns a poster into a PNG or JPG file (the share sheet, the gallery and the clipboard are the platform's: see the Android extensions of this object). */
object FlexExport {
    private const val DIR = "shared"
    private const val MAX_AGE_MS = 24L * 60 * 60 * 1000

    /**
     * Draws the card with its shorter side [short] pixels long (1080: 1080 × 1350 for a post, 1920 × 1080 for 16:9).
     * The height comes from the layout: fixed by the size, or by the content for Free size, where a card shorter than
     * it is wide is scaled up to keep its height at [short] too. [opaque] fills the bitmap white first (for JPG, which
     * has no transparency).
     */
    fun render(
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        short: Int = FLEX_CARD_SHORT,
        opaque: Boolean = false,
        /** The layout when the caller already has it (a playing video redraws the same layout for every frame). */
        plan: FlexPlan = FlexPainter.plan(spec, content, assets)
    ): ImageBitmap {
        val k = short / minOf(plan.width, plan.height).coerceAtLeast(1f)
        val width = (plan.width * k).roundToInt().coerceAtLeast(1)
        val height = (plan.height * k).roundToInt().coerceAtLeast(1)
        val bitmap = ImageBitmap(width, height)
        val canvas = Canvas(bitmap)
        if (opaque) canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), flexBarePaint().also { it.argb = AColor.WHITE })
        FlexPainter.draw(canvas, width.toFloat(), spec, content, assets, plan)
        return bitmap
    }

    /** The cache folder the exported files go to, with the old ones cleared; null when Flex is not set up. */
    private fun sharedDir(): String? {
        val cache = FlexEnv.services?.files?.cacheDir ?: return null
        val dir = joinPath(cache, DIR)
        Fs.mkdirs(dir)
        val now = nowMillis()
        Fs.list(dir)?.forEach { name ->
            val f = joinPath(dir, name)
            if (name.startsWith("flex_") && now - Fs.lastModified(f) > MAX_AGE_MS) Fs.delete(f)
        }
        return dir
    }

    /** Writes [bitmap] into the cache folder as [format] (JPG at quality 95) and returns the file's path, null when it failed. Call off the main thread. */
    fun write(bitmap: ImageBitmap, format: FlexImageFormat): String? = runCatching {
        val dir = sharedDir() ?: return@runCatching null
        val now = nowMillis()
        var file = joinPath(dir, "flex_$now.${format.extension}")
        var n = 1
        while (Fs.isFile(file)) file = joinPath(dir, "flex_${now}_${n++}.${format.extension}")
        val bytes = (if (format == FlexImageFormat.PNG) encodePng(bitmap) else encodeJpeg(bitmap, 95)) ?: error("compress failed")
        if (!Fs.writeBytes(file, bytes)) error("write failed")
        file
    }.getOrNull()

    /** A new, unused path in the cache's shared folder (old files are cleared as in [write]), or null. */
    fun newFile(extension: String): String? = runCatching {
        val dir = sharedDir() ?: return@runCatching null
        val now = nowMillis()
        var file = joinPath(dir, "flex_$now.$extension")
        var n = 1
        while (Fs.isFile(file)) file = joinPath(dir, "flex_${now}_${n++}.$extension")
        file
    }.getOrNull()
}
