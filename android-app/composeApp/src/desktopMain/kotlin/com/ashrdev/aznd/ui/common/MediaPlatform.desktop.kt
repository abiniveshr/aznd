package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyIntoFolder
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.fileFromUri
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.nowMillis
import com.ashrdev.aznd.platform.pickFile
import com.ashrdev.aznd.platform.videoExtension
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val VIDEO_NAMES = setOf("mp4", "webm", "3gp", "mkv", "mov", "avi", "m4v")

/**
 * No camera on desktop: "take photo" / "record video" open the native image / video chooser, and the gallery button
 * accepts either. The chosen file is copied into `<dataDir>/session_photos` (like Android's MediaFiles) and its
 * `file:///` uri is handed back. A video whose extension the app does not know (mov, avi, ...) is stored as `.mp4`
 * so [isVideoUri] still recognises it.
 */
@Composable
actual fun rememberMediaSources(prefix: String, onPicked: (uri: String, isVideo: Boolean) -> Unit): MediaSources {
    val scope = rememberCoroutineScope()
    val services = currentAppServices()
    val latest by rememberUpdatedState(onPicked)
    return remember(prefix, scope, services) {
        fun pick(type: FileKitType) {
            scope.launch {
                val source = pickFile(type) ?: return@launch
                val video = source.extension.lowercase() in VIDEO_NAMES
                val ext = if (video) videoExtension(source.name) else cleanExtension(source.name)
                val copied = withContext(Dispatchers.IO) {
                    copyIntoFolder(source, File(services.files.dataDir, "session_photos"), prefix, ext)
                }
                if (copied != null) latest(fileUri(copied), video) else services.toaster.show("Couldn't read that file")
            }
        }
        MediaSources(
            takePhoto = { pick(FileKitType.Image) },
            recordVideo = { pick(FileKitType.Video) },
            gallery = { pick(FileKitType.ImageAndVideo) }
        )
    }
}

/** Open: the system's default viewer for the file (xdg-open via java.awt.Desktop). Save: a Save As dialog that copies the file. */
@Composable
actual fun rememberMediaActions(): MediaActions {
    val services = currentAppServices()
    return remember(services) {
        MediaActions(
            openInGallery = { uri ->
                val file = fileFromUri(uri)
                if (file == null || !file.isFile) {
                    services.toaster.show("Couldn't find that file")
                } else {
                    Thread {
                        val opened = runCatching {
                            java.awt.Desktop.isDesktopSupported() &&
                                java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)
                                .also { if (it) java.awt.Desktop.getDesktop().open(file) }
                        }.getOrDefault(false)
                        if (!opened) services.toaster.show("No viewer found: ${file.absolutePath}")
                    }.apply { isDaemon = true }.start()
                }
            },
            saveToDevice = { uri ->
                val source = fileFromUri(uri)?.takeIf { it.isFile }
                if (source == null) {
                    services.toaster.show("Couldn't find that file")
                } else {
                    val ext = source.extension.ifBlank { "jpg" }
                    val target = try {
                        FileKit.openFileSaver(suggestedName = "aznd_${nowMillis()}", extension = ext)?.file
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        System.err.println("aznd: save dialog failed: $e")
                        null
                    }
                    if (target != null) {
                        val ok = withContext(Dispatchers.IO) { runCatching { source.copyTo(target, overwrite = true) }.isSuccess }
                        services.toaster.show(if (ok) "Saved to ${target.name}" else "Couldn't save the file")
                    }
                }
            }
        )
    }
}

/** No video player on desktop yet: the surface draws nothing and start/pause do nothing (the poster frame is not available either). */
@Composable
actual fun VideoSurface(uri: String, onCompleted: () -> Unit, modifier: Modifier): VideoControl =
    remember {
        object : VideoControl {
            override fun start() {}
            override fun pause() {}
        }
    }
