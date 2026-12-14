package com.ashrdev.aznd.data.manage

import com.ashrdev.aznd.platform.AppFiles
import java.io.File
import java.net.URI

// Desktop: P5 (photos are stored by the desktop app; the same folders are used for now).
actual class PhotoFiles actual constructor(private val files: AppFiles) {
    private val folders = listOf("session_photos", "streak_images", "picked_images", "exercise_photos")

    actual fun deletePath(path: String?) {
        if (path == null) return
        val file = File(path)
        val inside = folders.any { file.parentFile?.absolutePath == File(files.dataDir, it).absolutePath }
        if (inside && file.isFile) file.delete()
    }

    actual fun delete(uris: Collection<String?>) {
        for (raw in uris.filterNotNull().distinct()) {
            val name = runCatching { URI(raw).path?.trimEnd('/')?.substringAfterLast('/') }.getOrNull()
                ?.takeIf { it.isNotBlank() && !it.contains('/') && !it.contains("..") } ?: continue
            for (folder in folders) {
                val file = File(File(files.dataDir, folder), name)
                if (file.isFile) file.delete()
            }
        }
    }
}
