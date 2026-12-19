package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri

private object AndroidFlexVideoEncoder : FlexVideoEncoder {
    override val supported: Boolean get() = FlexFonts.appContext != null
    override val maxShort: Int get() = FlexVideo.MAX_SHORT

    override fun videoOf(spec: FlexSpec, content: FlexContent): String? = FlexVideo.videoOf(spec, content)

    override fun videoSize(planW: Float, planH: Float, short: Int): Pair<Int, Int> = FlexVideo.videoSize(planW, planH, short)

    override fun openFrames(videoUri: String, outW: Int, outH: Int): FlexVideoFrames? {
        val context = FlexFonts.appContext ?: return null
        val reader = runCatching { VideoFrameReader(context, videoUri.toUri(), outW, outH) }.getOrNull() ?: return null
        return object : FlexVideoFrames {
            override fun next(): Pair<ImageBitmap, Long>? = reader.next()?.let { (frame, pts) -> frame.asImageBitmap() to pts }
            override fun close() = reader.close()
        }
    }

    override fun export(
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        videoUri: String,
        short: Int,
        onProgress: (Float) -> Unit
    ): String? {
        val context = FlexFonts.appContext ?: return null
        return FlexVideo.export(context, spec, content, assets, videoUri, short, onProgress)?.path
    }
}

actual fun flexVideoEncoder(): FlexVideoEncoder = AndroidFlexVideoEncoder
