package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.ashrdev.aznd.ui.common.MediaFiles
import com.ashrdev.aznd.ui.common.PhotoStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * What a kept picture was made from, stored beside it (see [FlexSavedImages.keepFile]) so the Saved page can open the poster in the
 * editor again: the preset's [presetId] and [name], its own [spec] (layout and look, no data) and the person's data choices
 * ([bindings]).
 */
class FlexSavedSource(val presetId: Long, val name: String, val spec: FlexSpec, val bindings: FlexBindings)

/**
 * The cards the person exported (shared or saved to the gallery), kept as PNGs so the Saved page can show them again.
 *
 * They live in filesDir/session_photos/flex_saved: session_photos is the folder [PhotoStore.newPhotoUri] already
 * creates FileProvider uris in, and a FileProvider path covers everything below its folder, so no new entry in the
 * FileProvider paths file is needed. (If that file only lists session_photos by a narrower rule, add
 * `<files-path name="flex_saved" path="session_photos/flex_saved/" />`.)
 */
object FlexSavedImages {
    private const val PARENT = "session_photos"
    private const val DIR = "flex_saved"
    private const val PREFIX = "flex_"

    private fun dir(context: Context): File =
        File(File(context.filesDir, PARENT), DIR).apply { mkdirs() }

    /** Writes [bitmap] as a PNG and returns the file, null when it could not be written. Call off the main thread. */
    fun keep(context: Context, bitmap: Bitmap): File? = runCatching {
        val folder = dir(context)
        var file = File(folder, "$PREFIX${System.currentTimeMillis()}.png")
        // Two cards in the same millisecond must not overwrite each other.
        var n = 1
        while (file.exists()) file = File(folder, "$PREFIX${System.currentTimeMillis()}_${n++}.png")
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) error("compress failed")
        }
        file
    }.getOrNull()

    /**
     * Keeps a copy of [source] (a PNG, JPG or MP4 file) under its own extension; null when it could not be copied. With [from] a small
     * JSON file is written beside the copy ([sourceOf] reads it back); failing to write it does not fail the copy. Call off the main thread.
     */
    fun keepFile(context: Context, source: File, from: FlexSavedSource? = null): File? = runCatching {
        val folder = dir(context)
        val ext = source.extension.ifEmpty { "png" }
        var file = File(folder, "$PREFIX${System.currentTimeMillis()}.$ext")
        var n = 1
        while (file.exists()) file = File(folder, "$PREFIX${System.currentTimeMillis()}_${n++}.$ext")
        source.copyTo(file)
        if (from != null) runCatching { writeSource(file, from) }
        file
    }.getOrNull()

    /** The file beside the kept picture [file] that holds what it was made from. */
    private fun sidecarOf(file: File): File = File(file.parentFile, file.nameWithoutExtension + ".flex.json")

    private fun writeSource(file: File, from: FlexSavedSource) {
        val cards = JSONArray()
        from.bindings.forEach { (id, b) -> cards.put(bindingToJson(b).put("id", id)) }
        val json = JSONObject()
            .put("presetId", from.presetId)
            .put("name", from.name)
            .put("spec", specToJson(from.spec))
            .put("cards", cards)
        sidecarOf(file).writeText(json.toString())
    }

    /** What the kept picture [file] was made from; null when it has no such file or it cannot be read. Call off the main thread. */
    fun sourceOf(file: File): FlexSavedSource? = runCatching {
        val side = sidecarOf(file)
        if (!side.isFile) return@runCatching null
        val json = JSONObject(side.readText())
        val cards = json.getJSONArray("cards")
        val bindings = LinkedHashMap<Int, FlexBinding>()
        for (i in 0 until cards.length()) {
            val o = cards.getJSONObject(i)
            bindings[o.getInt("id")] = bindingFromJson(o)
        }
        FlexSavedSource(json.getLong("presetId"), json.optString("name"), specFromJson(json.getJSONObject("spec")), bindings)
    }.getOrNull()

    /** The kept cards, newest first. */
    fun list(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile && (f.name.endsWith(".png") || f.name.endsWith(".jpg") || f.name.endsWith(".mp4")) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    /** Deletes the kept picture and the file beside it that says what it was made from. */
    fun delete(file: File) {
        runCatching { file.delete() }
        runCatching { sidecarOf(file).delete() }
    }

    /** A FileProvider uri for [file], for the share sheet or saving to the gallery. */
    fun uriOf(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, PhotoStore.authority(context), file)

    /**
     * [file] decoded with its longer side at most about [maxSide] pixels (it is subsampled by powers of two, so it can
     * be up to twice that), for the grid. Null when it cannot be read. Call off the main thread.
     */
    fun thumbnail(file: File, maxSide: Int): Bitmap? = if (file.name.endsWith(".mp4")) {
        MediaFiles.videoFrameOfFile(file, maxSide)
    } else runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (largest / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
