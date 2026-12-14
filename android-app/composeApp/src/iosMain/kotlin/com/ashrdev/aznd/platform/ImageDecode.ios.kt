package com.ashrdev.aznd.platform

import org.jetbrains.skia.Image
import platform.UIKit.UIImage
import platform.UIKit.UIImagePNGRepresentation

/**
 * The picture in [bytes] as a Skia image. Skia reads PNG, JPEG, WebP, GIF, BMP; for anything else the camera roll holds
 * (HEIC/HEIF) the system decoder (UIImage) re-encodes it as PNG first (orientation is applied by that step). Null if neither can read it.
 */
internal fun decodeEncodedImage(bytes: ByteArray): Image? {
    runCatching { return Image.makeFromEncoded(bytes) }
    val png = UIImage(data = bytes.toNSData())?.let { UIImagePNGRepresentation(it) } ?: return null
    return runCatching { Image.makeFromEncoded(png.toByteArray()) }.getOrNull()
}
