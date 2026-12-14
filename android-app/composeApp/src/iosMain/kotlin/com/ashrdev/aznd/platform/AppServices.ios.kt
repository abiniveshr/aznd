package com.ashrdev.aznd.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ashrdev.aznd.data.AppDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSURL
import platform.Foundation.setValue
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

/** The latest [Toaster] message, for the in-app snackbar in MainViewController (same contract as the desktop one). */
object IosToasts {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    var durationMillis: Long = 2500L
        private set

    internal fun post(text: String, long: Boolean) {
        durationMillis = if (long) 3500L else 2500L
        _message.value = text
    }

    fun clear() {
        _message.value = null
    }
}

/** The view controller on top of the key window (what a share sheet is presented from), or null before a window exists. */
internal fun topViewController(): UIViewController? {
    @Suppress("DEPRECATION")
    var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (true) vc = vc?.presentedViewController ?: break
    return vc
}

private object IosToaster : Toaster {
    override fun show(message: String, long: Boolean) {
        IosToasts.post(message, long)
    }
}

/** Presents the system share sheet for [items] (strings, file NSURLs, images) from the top view controller, on the main thread; nothing happens when no window exists. */
@OptIn(ExperimentalForeignApi::class)
internal fun presentShareSheet(items: List<Any>, subject: String? = null) {
    MainThread.post {
        val top = topViewController() ?: return@post
        val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
        if (!subject.isNullOrBlank()) sheet.setValue(subject, forKey = "subject")
        // iPad shows the sheet as a popover, which needs an anchor.
        sheet.popoverPresentationController?.let {
            it.sourceView = top.view
            it.sourceRect = top.view.bounds
        }
        top.presentViewController(sheet, animated = true, completion = null)
    }
}

private class IosSharer(private val toaster: Toaster) : Sharer {
    private fun present(items: List<Any>, subject: String? = null) {
        presentShareSheet(items, subject)
    }

    override fun shareText(subject: String, body: String, imageUri: String?) {
        val items = mutableListOf<Any>(body)
        pathFromUri(imageUri)?.takeIf { Fs.isFile(it) }?.let { items.add(NSURL.fileURLWithPath(it)) }
        present(items, subject)
    }

    override fun shareImage(uri: String) {
        val path = pathFromUri(uri)?.takeIf { Fs.isFile(it) }
        if (path == null) toaster.show("Couldn't find that image") else present(listOf(NSURL.fileURLWithPath(path)))
    }

    override fun copyImageToClipboard(uri: String) {
        val image = pathFromUri(uri)?.takeIf { Fs.isFile(it) }?.let { UIImage.imageWithContentsOfFile(it) }
        MainThread.post {
            if (image != null) UIPasteboard.generalPasteboard.image = image
            toaster.show(if (image != null) "Image copied" else "Couldn't copy the image")
        }
    }
}

// iOS: local notifications (reminders, rest timer, "workout in progress") are not implemented yet: the app reports that it can't notify.
private object IosNotifier : Notifier {
    override fun canNotify(): Boolean = false
    override fun syncReminders() {}
    override fun scheduleRestTimer(endsAt: Long) {}
    override fun cancelRestTimer() {}
    override fun syncActiveWorkout() {}
    override fun cancelActiveWorkout() {}
    override fun showActiveWorkout(sessionId: Long, workoutName: String, startedAt: Long, setsDone: Int, setsTotal: Int) {}
    override fun claimNotificationPermissionAsk(): Boolean = false
}

/** The iOS app's services. */
fun iosAppServices(): AppServices =
    AppServices(IosSettingsFactory(), IosSharer(IosToaster), IosNotifier, IosFiles(), IosToaster)

@Composable
actual fun rememberPlatformAppServices(): AppServices = remember { iosAppServices() }

@Composable
actual fun rememberPlatformAppDatabase(): AppDatabase = error("The iOS app provides its database through LocalAppDatabase")
