package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** True for a URI the app stored as a video (by its extension; videos are always .mp4 / .webm / .3gp / .mkv). */
fun isVideoUri(uri: String?): Boolean {
    val u = uri ?: return false
    val path = u.substringBefore('?').lowercase()
    return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".3gp") || path.endsWith(".mkv")
}

/** The three ways to add a photo or video: take a photo, record a video, or pick either from the gallery. */
class MediaSources(val takePhoto: () -> Unit, val recordVideo: () -> Unit, val gallery: () -> Unit)

/**
 * The platform's capture and gallery launchers. Whatever is chosen ends up as the app's own file and its uri string
 * goes to [onPicked] with whether it is a video. [prefix] starts the stored file name.
 */
@Composable
expect fun rememberMediaSources(prefix: String, onPicked: (uri: String, isVideo: Boolean) -> Unit): MediaSources

/** What the viewers do with a stored photo or video: open it in the system gallery, or save a copy to the device. */
class MediaActions(val openInGallery: (uri: String) -> Unit, val saveToDevice: suspend (uri: String) -> Unit)

@Composable
expect fun rememberMediaActions(): MediaActions

/** Starts and pauses the platform's video view. */
interface VideoControl {
    fun start()
    fun pause()
}

/**
 * The platform's video view for [uri] (not started), filling [modifier]; [onCompleted] runs when it plays to the end.
 * The view is stopped when it leaves the composition.
 */
@Composable
expect fun VideoSurface(uri: String, onCompleted: () -> Unit, modifier: Modifier): VideoControl
