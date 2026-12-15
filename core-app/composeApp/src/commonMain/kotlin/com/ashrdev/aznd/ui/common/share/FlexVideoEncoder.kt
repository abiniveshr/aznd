package com.ashrdev.aznd.ui.common.share

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Exports a poster that has a video in it as an MP4. Where the platform has no encoder ([supported] false) video export is
 * not offered and a poster is exported as a still. Android: MediaCodec / MediaMuxer (see FlexVideo); desktop: unsupported.
 */
interface FlexVideoEncoder {
    /** Whether this platform can make MP4 files from a poster with a video in it. */
    val supported: Boolean

    /** The longest the shorter side of an exported video is (encoders on many phones top out at 1080p). */
    val maxShort: Int

    /** The video that moves in this poster (the first one its blocks use), or null for a still poster. */
    fun videoOf(spec: FlexSpec, content: FlexContent): String?

    /** The exported size for a poster [planW] x [planH] (card units) asked at [short]: capped for encoders, multiples of 16. */
    fun videoSize(planW: Float, planH: Float, short: Int): Pair<Int, Int>

    /** Reads the frames of the video at [videoUri] as pictures of exactly [outW] x [outH], or null when it cannot be opened. */
    fun openFrames(videoUri: String, outW: Int, outH: Int): FlexVideoFrames?

    /** Makes the MP4 of [spec] (its video [videoUri] playing, drawn [short] pixels on its shorter side); the file's path, or null when it cannot be made. */
    fun export(
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        videoUri: String,
        short: Int,
        onProgress: (Float) -> Unit = {}
    ): String?
}

/** The frames of a video in order, with their times in microseconds. */
interface FlexVideoFrames {
    /** The next frame and its time (us), or null after the last one. */
    fun next(): Pair<ImageBitmap, Long>?
    fun close()
}

/** [assets] with the picture of [uri] replaced by [frame]. */
internal fun flexWithVideoFrame(assets: FlexAssets, uri: String, frame: ImageBitmap): FlexAssets =
    FlexAssets(assets.background, assets.images + (uri to frame), assets.ready)

/** The platform's video encoder. */
expect fun flexVideoEncoder(): FlexVideoEncoder
