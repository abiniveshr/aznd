package com.ashrdev.aznd.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.ashrdev.aznd.platform.Fs
import com.ashrdev.aznd.platform.MainThread
import com.ashrdev.aznd.platform.cleanExtension
import com.ashrdev.aznd.platform.copyPickedInto
import com.ashrdev.aznd.platform.currentAppServices
import com.ashrdev.aznd.platform.fileUri
import com.ashrdev.aznd.platform.joinPath
import com.ashrdev.aznd.platform.pathFromUri
import com.ashrdev.aznd.platform.pickCameraPhoto
import com.ashrdev.aznd.platform.pickFile
import com.ashrdev.aznd.platform.pickedName
import com.ashrdev.aznd.platform.presentShareSheet
import com.ashrdev.aznd.platform.videoExtension
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.launch
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerLayer
import platform.AVFoundation.currentItem
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.seekToTime
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSURL
import platform.UIKit.UIImage
import platform.UIKit.UIImageWriteToSavedPhotosAlbum
import platform.UIKit.UISaveVideoAtPathToSavedPhotosAlbum
import platform.UIKit.UIView
import platform.darwin.NSObjectProtocol
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ObjCClass
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIViewMeta
import kotlinx.cinterop.ExportObjCClass

private val VIDEO_NAMES = setOf("mp4", "webm", "3gp", "mkv", "mov", "avi", "m4v")

/**
 * "Take photo" opens the system camera, "record video" and the gallery button the photo library (videos / photos and videos). The chosen
 * file is copied into `<dataDir>/session_photos` (like Android's MediaFiles) and its `file:///` uri handed back. A video
 * whose extension the app does not know (mov, m4v ...) is stored as `.mp4` so [isVideoUri] still recognises it (the bytes are
 * not converted; AVPlayer plays by content).
 */
@Composable
actual fun rememberMediaSources(prefix: String, onPicked: (uri: String, isVideo: Boolean) -> Unit): MediaSources {
    val scope = rememberCoroutineScope()
    val services = currentAppServices()
    val latest by rememberUpdatedState(onPicked)
    return remember(prefix, scope, services) {
        fun finish(source: PlatformFile?) {
            if (source == null) return
            scope.launch {
                val name = source.pickedName()
                val video = name.substringAfterLast('.', "").lowercase() in VIDEO_NAMES
                val ext = if (video) videoExtension(name) else cleanExtension(name)
                val copied = copyPickedInto(source, joinPath(services.files.dataDir, "session_photos"), prefix, ext)
                if (copied != null) latest(fileUri(copied), video) else services.toaster.show("Couldn't read that file")
            }
        }
        MediaSources(
            takePhoto = { scope.launch { finish(pickCameraPhoto()) } },
            // FileKit's camera only takes photos: "record video" opens the video library instead.
            recordVideo = { scope.launch { finish(pickFile(FileKitType.Video)) } },
            gallery = { scope.launch { finish(pickFile(FileKitType.ImageAndVideo)) } }
        )
    }
}

/**
 * Open: the share sheet for the file (iOS has no "open in Photos" for a file in the app's folder; the sheet offers Quick Look,
 * Save Image / Save Video and other apps). Save: the photo library (needs NSPhotoLibraryAddUsageDescription in Info.plist).
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberMediaActions(): MediaActions {
    val services = currentAppServices()
    return remember(services) {
        MediaActions(
            openInGallery = { uri ->
                val path = pathFromUri(uri)?.takeIf { Fs.isFile(it) }
                if (path == null) services.toaster.show("Couldn't find that file") else presentShareSheet(listOf(NSURL.fileURLWithPath(path)))
            },
            saveToDevice = { uri ->
                val path = pathFromUri(uri)?.takeIf { Fs.isFile(it) }
                if (path == null) {
                    services.toaster.show("Couldn't find that file")
                } else {
                    MainThread.post {
                        if (isVideoUri(uri)) {
                            UISaveVideoAtPathToSavedPhotosAlbum(path, null, null, null)
                            services.toaster.show("Saving to Photos")
                        } else {
                            val image = UIImage.imageWithContentsOfFile(path)
                            if (image != null) UIImageWriteToSavedPhotosAlbum(image, null, null, null)
                            services.toaster.show(if (image != null) "Saving to Photos" else "Couldn't save the file")
                        }
                    }
                }
            }
        )
    }
}

/** A UIView whose backing layer is an AVPlayerLayer, so the video follows the view's size with no layout code. */
@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
@ExportObjCClass
private class PlayerView : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    companion object : UIViewMeta() {
        override fun layerClass(): ObjCClass = AVPlayerLayer
    }
}

/** An AVPlayer in a [PlayerView] (UIKitView); [onCompleted] runs when it plays to the end. Stopped when it leaves the composition. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
actual fun VideoSurface(uri: String, onCompleted: () -> Unit, modifier: Modifier): VideoControl {
    val latestCompleted by rememberUpdatedState(onCompleted)
    val player = remember(uri) { pathFromUri(uri)?.let { AVPlayer(uRL = NSURL.fileURLWithPath(it)) } }
    DisposableEffect(player) {
        var observer: NSObjectProtocol? = null
        if (player != null) {
            observer = NSNotificationCenter.defaultCenter.addObserverForName(
                AVPlayerItemDidPlayToEndTimeNotification, player.currentItem, null
            ) { _ ->
                player.seekToTime(kCMTimeZero.readValue())
                latestCompleted()
            }
        }
        onDispose {
            observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
            player?.pause()
        }
    }
    UIKitView(
        factory = {
            PlayerView().also { v ->
                val l = v.layer as AVPlayerLayer
                l.player = player
                l.videoGravity = AVLayerVideoGravityResizeAspect
            }
        },
        modifier = modifier,
    )
    return remember(player) {
        object : VideoControl {
            override fun start() { player?.play() }
            override fun pause() { player?.pause() }
        }
    }
}
