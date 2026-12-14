package com.ashrdev.aznd.ui.common

import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberMediaSources(prefix: String, onPicked: (uri: String, isVideo: Boolean) -> Unit): MediaSources {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onPicked)
    var pending by remember { mutableStateOf<Pair<java.io.File, Uri>?>(null) }

    fun finishCapture(success: Boolean, video: Boolean) {
        val p = pending
        pending = null
        if (p == null) return
        if (success && p.first.exists() && p.first.length() > 0L) latest(p.second.toString(), video) else p.first.delete()
    }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { finishCapture(it, video = false) }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { finishCapture(it, video = true) }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { source ->
        if (source != null) scope.launch {
            val video = MediaFiles.pickedIsVideo(context, source)
            val copied = withContext(Dispatchers.IO) { MediaFiles.copyIn(context, source, video, prefix) }
            if (copied != null) latest(copied.toString(), video)
            else Toast.makeText(context, "Couldn't read that file", Toast.LENGTH_SHORT).show()
        }
    }

    return remember(prefix) {
        MediaSources(
            takePhoto = {
                val file = MediaFiles.newFile(context, video = false, prefix = prefix)
                pending = file
                photoLauncher.launch(file.second)
            },
            recordVideo = {
                val file = MediaFiles.newFile(context, video = true, prefix = prefix)
                pending = file
                videoLauncher.launch(file.second)
            },
            gallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
        )
    }
}

@Composable
actual fun rememberMediaActions(): MediaActions {
    val context = LocalContext.current
    return remember(context) {
        MediaActions(
            openInGallery = { openInGallery(context, it.toUri()) },
            saveToDevice = { saveMediaToDevice(context, it.toUri()) }
        )
    }
}

/**
 * The platform VideoView, so no player library is needed. Paused until [VideoControl.start].
 */
@Composable
actual fun VideoSurface(uri: String, onCompleted: () -> Unit, modifier: Modifier): VideoControl {
    val context = LocalContext.current
    val completed by rememberUpdatedState(onCompleted)
    val view = remember(uri) {
        VideoView(context).apply {
            setVideoURI(uri.toUri())
            setOnCompletionListener { completed() }
        }
    }
    DisposableEffect(view) { onDispose { view.stopPlayback() } }
    AndroidView(factory = { view }, modifier = modifier)
    return remember(view) {
        object : VideoControl {
            override fun start() = view.start()
            override fun pause() = view.pause()
        }
    }
}
