package com.ashrdev.aznd.data.manage

import com.ashrdev.aznd.platform.AppFiles
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.fileName
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.parentPath
import com.ashrdev.aznd.platform.pathFromUri

actual class PhotoFiles actual constructor(private val files: AppFiles) {
    private val folders = listOf("session_photos", "streak_images", "picked_images", "exercise_photos")

    actual fun deletePath(path: String?) {
        if (path == null) return
        val parent = parentPath(path)
        val inside = folders.any { parent == joinPath(files.dataDir, it).trimEnd('/') }
        if (inside && Fs.isFile(path)) Fs.delete(path)
    }

    actual fun delete(uris: Collection<String?>) {
        for (raw in uris.filterNotNull().distinct()) {
            val name = pathFromUri(raw)?.let { fileName(it) }
                ?.takeIf { it.isNotBlank() && !it.contains('/') && !it.contains("..") } ?: continue
            for (folder in folders) {
                val file = joinPath(joinPath(files.dataDir, folder), name)
                if (Fs.isFile(file)) Fs.delete(file)
            }
        }
    }
}
