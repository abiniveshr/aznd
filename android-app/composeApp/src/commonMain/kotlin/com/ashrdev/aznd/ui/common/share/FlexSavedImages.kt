package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.encodePng
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.json.JSONObject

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

    /** The folder the kept cards are in (made when missing); null when Flex is not set up. */
    private fun dir(): String? {
        val data = FlexEnv.services?.files?.dataDir ?: return null
        return joinPath(joinPath(data, PARENT), DIR).also { Fs.mkdirs(it) }
    }

    private fun nameOf(path: String): String = path.substringAfterLast('/')

    private fun extensionOf(path: String): String = nameOf(path).substringAfterLast('.', "")

    private fun withoutExtension(path: String): String {
        val name = nameOf(path)
        val dot = name.lastIndexOf('.')
        return if (dot < 0) path else path.substring(0, path.length - name.length) + name.substring(0, dot)
    }

    /** Writes [bitmap] as a PNG and returns the file's path, null when it could not be written. Call off the main thread. */
    fun keep(bitmap: ImageBitmap): String? = runCatching {
        val folder = dir() ?: return@runCatching null
        var file = joinPath(folder, "$PREFIX${nowMillis()}.png")
        // Two cards in the same millisecond must not overwrite each other.
        var n = 1
        while (Fs.isFile(file)) file = joinPath(folder, "$PREFIX${nowMillis()}_${n++}.png")
        val bytes = encodePng(bitmap) ?: error("compress failed")
        if (!Fs.writeBytes(file, bytes)) error("write failed")
        file
    }.getOrNull()

    /**
     * Keeps a copy of the file [source] (a PNG, JPG or MP4) under its own extension; null when it could not be copied. With [from] a small
     * JSON file is written beside the copy ([sourceOf] reads it back); failing to write it does not fail the copy. Call off the main thread.
     */
    fun keepFile(source: String, from: FlexSavedSource? = null): String? = runCatching {
        val folder = dir() ?: return@runCatching null
        val ext = extensionOf(source).ifEmpty { "png" }
        var file = joinPath(folder, "$PREFIX${nowMillis()}.$ext")
        var n = 1
        while (Fs.isFile(file)) file = joinPath(folder, "$PREFIX${nowMillis()}_${n++}.$ext")
        if (!Fs.writeBytes(file, Fs.readBytes(source) ?: error("unreadable"))) error("write failed")
        if (from != null) runCatching { writeSource(file, from) }
        file
    }.getOrNull()

    /** The file beside the kept picture [file] that holds what it was made from. */
    private fun sidecarOf(file: String): String = withoutExtension(file) + ".flex.json"

    private fun writeSource(file: String, from: FlexSavedSource) {
        val cards = JSONArray()
        from.bindings.forEach { (id, b) -> cards.put(bindingToJson(b).put("id", id)) }
        val json = JSONObject()
            .put("presetId", from.presetId)
            .put("name", from.name)
            .put("spec", specToJson(from.spec))
            .put("cards", cards)
        Fs.writeBytes(sidecarOf(file), json.toString().encodeToByteArray())
    }

    /** What the kept picture [file] was made from; null when it has no such file or it cannot be read. Call off the main thread. */
    fun sourceOf(file: String): FlexSavedSource? = runCatching {
        val side = sidecarOf(file)
        if (!Fs.isFile(side)) return@runCatching null
        val json = JSONObject((Fs.readBytes(side) ?: return@runCatching null).decodeToString())
        val cards = json.getJSONArray("cards")
        val bindings = LinkedHashMap<Int, FlexBinding>()
        for (i in 0 until cards.length()) {
            val o = cards.getJSONObject(i)
            bindings[o.getInt("id")] = bindingFromJson(o)
        }
        FlexSavedSource(json.getLong("presetId"), json.optString("name"), specFromJson(json.getJSONObject("spec")), bindings)
    }.getOrNull()

    /** The paths of the kept cards, newest first. */
    fun list(): List<String> {
        val folder = dir() ?: return emptyList()
        return (Fs.list(folder) ?: emptyList())
            .filter { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".mp4") }
            .map { joinPath(folder, it) }
            .filter { Fs.isFile(it) }
            .sortedByDescending { Fs.lastModified(it) }
    }

    /** Deletes the kept picture and the file beside it that says what it was made from. */
    fun delete(file: String) {
        runCatching { Fs.delete(file) }
        runCatching { Fs.delete(sidecarOf(file)) }
    }
}
