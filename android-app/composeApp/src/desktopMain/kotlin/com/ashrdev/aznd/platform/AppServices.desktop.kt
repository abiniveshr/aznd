package com.ashrdev.aznd.platform

import java.awt.Desktop
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Desktop files under ~/.local/share/aznd (XDG data home) and ~/.cache/aznd. Share = clipboard / file manager;
 * toasts are printed and shown in the window ([DesktopToasts]).
 */
class DesktopFiles(
    override val dataDir: String = xdg("XDG_DATA_HOME", ".local/share"),
    override val cacheDir: String = xdg("XDG_CACHE_HOME", ".cache"),
) : AppFiles

private fun xdg(env: String, fallback: String): String {
    val base = System.getenv(env)?.takeIf { it.isNotBlank() } ?: File(System.getProperty("user.home"), fallback).path
    return File(base, "aznd").apply { mkdirs() }.absolutePath
}

/**
 * The latest [Toaster] message, for the in-window snackbar in Main.kt. The host shows it for [durationMillis] and then calls
 * [clear]; a message equal to the one on screen does not restart the timer.
 */
object DesktopToasts {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    @Volatile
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

private class DesktopSharer(private val toaster: Toaster) : Sharer {
    private fun clipboard() = runCatching { Toolkit.getDefaultToolkit().systemClipboard }.getOrNull()

    /** Desktop has no share sheet: subject and body go to the clipboard (an attached image is not included). */
    override fun shareText(subject: String, body: String, imageUri: String?) {
        val text = listOf(subject, body).filter { it.isNotBlank() }.joinToString("\n\n")
        val ok = runCatching { clipboard()!!.setContents(StringSelection(text), null) }.isSuccess
        toaster.show(if (ok) "Copied to clipboard" else "Couldn't reach the clipboard")
    }

    /** Opens the folder holding the image (the default file manager) when the desktop supports it. */
    override fun shareImage(uri: String) {
        val file = fileFromUri(uri)?.takeIf { it.exists() }
        if (file == null) {
            toaster.show("Couldn't find that image")
            return
        }
        val folder = file.parentFile ?: file
        Thread {
            val opened = runCatching {
                Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)
                    .also { if (it) Desktop.getDesktop().open(folder) }
            }.getOrDefault(false)
            if (!opened) toaster.show("Image is at ${file.absolutePath}")
        }.apply { isDaemon = true }.start()
    }

    override fun copyImageToClipboard(uri: String) {
        val file = fileFromUri(uri)?.takeIf { it.isFile }
        Thread {
            val image = file?.let { runCatching { ImageIO.read(it) }.getOrNull() }
            val ok = image != null && runCatching { clipboard()!!.setContents(ImageSelection(image), null) }.isSuccess
            toaster.show(if (ok) "Image copied" else "Couldn't copy the image")
        }.apply { isDaemon = true }.start()
    }
}

private class ImageSelection(private val image: Image) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.imageFlavor
    override fun getTransferData(flavor: DataFlavor): Any {
        if (flavor != DataFlavor.imageFlavor) throw UnsupportedFlavorException(flavor)
        return image
    }
}

// Desktop: notifications are still placeholders (P5 follow-up).
private object DesktopNotifier : Notifier {
    override fun canNotify(): Boolean = false
    override fun syncReminders() {}
    override fun scheduleRestTimer(endsAt: Long) {}
    override fun cancelRestTimer() {}
    override fun syncActiveWorkout() {}
    override fun cancelActiveWorkout() {}
    override fun showActiveWorkout(sessionId: Long, workoutName: String, startedAt: Long, setsDone: Int, setsTotal: Int) {}
    override fun claimNotificationPermissionAsk(): Boolean = false
}

private object DesktopToaster : Toaster {
    override fun show(message: String, long: Boolean) {
        System.err.println("aznd: $message")
        DesktopToasts.post(message, long)
    }
}

/** The desktop app's services. */
fun desktopAppServices(): AppServices =
    AppServices(DesktopSettingsFactory(), DesktopSharer(DesktopToaster), DesktopNotifier, DesktopFiles(), DesktopToaster)

@androidx.compose.runtime.Composable
actual fun rememberPlatformAppServices(): AppServices = androidx.compose.runtime.remember { desktopAppServices() }

@androidx.compose.runtime.Composable
actual fun rememberPlatformAppDatabase(): com.ashrdev.aznd.data.AppDatabase = error("The desktop app provides its database through LocalAppDatabase")
