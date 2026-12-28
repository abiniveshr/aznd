package com.ashrdev.aznd.ui.body3d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.ashrdev.aznd.domain.nutrition.Sex
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.platform.LruMap
import com.ashrdev.aznd.platform.argbPixels
import com.ashrdev.aznd.platform.decodeImage
import com.ashrdev.aznd.platform.imageBitmapFromArgb
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** From where the flat figure shows the body. */
enum class BodyFace(val label: String, internal val file: String) { FRONT("Front", "front"), BACK("Back", "back") }

/** One drawing of the body without its colours: every pixel holds how light it is, which part it belongs to and how much of that is tendon. */
internal class BodyDrawing(val width: Int, val height: Int, val pixels: IntArray, val parts: List<BodyPartInfo>) {
    /** The part at a place, both shares of the size; null beside the body. */
    fun partAt(x: Float, y: Float): BodyPartInfo? {
        if (x < 0f || y < 0f || x >= 1f || y >= 1f) return null
        return parts.getOrNull(((pixels[(y * height).toInt() * width + (x * width).toInt()] shr 8) and 0xFF) - 1)
    }
}

/**
 * The flat figures: drawings of the 3D model from the front and the back that come with the app. Colouring one takes a moment on any thread and nothing of the
 * GPU, so they stand in for the model wherever it would be too much.
 */
internal object BodyDrawings {
    private const val DIR = "body/picture"
    private val lock = Mutex()
    private val drawings = HashMap<String, BodyDrawing>()
    private val coloured = LruMap<Triple<String, BodyStyle, Boolean>, ImageBitmap>(6)

    private fun nameOf(sex: Sex?, face: BodyFace) = (if (sex == Sex.FEMALE) "female_" else "male_") + face.file

    /** The drawing if it has been read already. */
    fun ready(sex: Sex?, face: BodyFace): BodyDrawing? = drawings[nameOf(sex, face)]

    suspend fun picture(sex: Sex?, face: BodyFace, style: BodyStyle): ImageBitmap = withContext(Dispatchers.Default) {
        lock.withLock {
            val name = nameOf(sex, face)
            coloured.getOrPut(Triple(name, style, true)) { paint(drawings.getOrPut(name) { read(name) }, style) }
        }
    }

    private fun read(name: String): BodyDrawing {
        val image = checkNotNull(decodeImage(AppAssets.readBytes("$DIR/$name.webp"))) { "body drawing $name" }
        val parts = AppAssets.readText("$DIR/parts.txt").trim().split("\n").map { it.trim() }.map { BodyParts.info(it, BodyParts.isUnknownMuscle(it), BodyParts.sideOf(it)) }
        return BodyDrawing(image.width, image.height, image.argbPixels(), parts)
    }

    /** The colour of every part by [style]; the figure is always whole, so what a style hides is grey and bones are drawn. */
    private fun colorOf(info: BodyPartInfo, style: BodyStyle): Color {
        val byPart = style.byPart[info.name] ?: style.byPart[BodyParts.baseName(info.name)]
        val own = if (info.isBone) byPart ?: style.bone else byPart ?: info.muscle?.let { style.byMuscle[it] } ?: info.group?.let { style.byGroup[it] } ?: style.muscleBase
        return if (own.visible) own.color.copy(alpha = 1f) else style.muscleBase.color.copy(alpha = 1f)
    }

    private fun paint(d: BodyDrawing, style: BodyStyle): ImageBitmap {
        val colors = IntArray(d.parts.size) { colorOf(d.parts[it], style).toArgb() }
        val out = IntArray(d.pixels.size)
        for (i in out.indices) {
            val p = d.pixels[i]
            val part = (p shr 8) and 0xFF
            if (part == 0 || part > colors.size) continue
            val light = ((p shr 16) and 0xFF) * LIGHT
            val sheet = (p and 0xFF) * TENDON_SHARE
            val c = colors[part - 1]
            // tendon takes some of the colour of its muscle, less light where the colours are dark
            fun mix(own: Int, tendon: Int): Int = ((own + (tendon - own) * sheet) * light).toInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (mix((c shr 16) and 0xFF, 222) shl 16) or (mix((c shr 8) and 0xFF, 214) shl 8) or mix(c and 0xFF, 198)
        }
        return imageBitmapFromArgb(out, d.width, d.height)
    }

    /** What full light makes of a colour, per step of the drawing's 255. */
    private const val LIGHT = 1.22f / 255f
    private const val TENDON_SHARE = 0.55f / 255f

    /** Width by height of a figure, for both sexes nearly the same. */
    const val ASPECT = 0.4f
}

/**
 * The flat figure from one side, coloured by [style] like the 3D body. It fills the height it is given; [onPick] hears which part was tapped (null beside the
 * body). Nothing is drawn while the drawing is read for the first time.
 */
@Composable
fun BodyPicture(style: BodyStyle, face: BodyFace, modifier: Modifier = Modifier, sex: Sex? = BodyShapeStore.sex, onPick: ((BodyPartInfo?) -> Unit)? = null) {
    val image by produceState<ImageBitmap?>(null, style, face, sex) {
        try {
            value = BodyDrawings.picture(sex, face, style)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            println("body: no drawing of the ${face.file}: ${e.message}")
        }
    }
    val pick by rememberUpdatedState(onPick)
    val tapped = if (onPick == null) Modifier else Modifier.pointerInput(sex, face) {
        detectTapGestures { at ->
            val shown = image ?: return@detectTapGestures
            val scale = minOf(size.width / shown.width.toFloat(), size.height / shown.height.toFloat())
            val x = (at.x - (size.width - shown.width * scale) / 2f) / (shown.width * scale)
            val y = (at.y - (size.height - shown.height * scale) / 2f) / (shown.height * scale)
            pick?.invoke(BodyDrawings.ready(sex, face)?.partAt(x, y))
        }
    }
    val said = remember(face) { "Body, ${face.label.lowercase()}" }
    Canvas(modifier.fillMaxHeight().aspectRatio(BodyDrawings.ASPECT, matchHeightConstraintsFirst = true).semantics { contentDescription = said }.then(tapped)) {
        val i = image ?: return@Canvas
        val scale = minOf(size.width / i.width, size.height / i.height)
        val w = (i.width * scale).toInt()
        val h = (i.height * scale).toInt()
        drawImage(
            i, dstOffset = IntOffset(((size.width - w) / 2f).toInt(), ((size.height - h) / 2f).toInt()), dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium
        )
    }
}
