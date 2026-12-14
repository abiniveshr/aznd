package com.ashrdev.aznd.ui.common.share

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import com.ashrdev.aznd.ui.common.MediaFiles
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "FlexVideo"

/**
 * Posters with a video in them. The poster's photo block shows the video's first frame like any picture (the
 * loaded bitmap); playing or exporting swaps that bitmap for each decoded frame and draws the poster again, so crop,
 * corners and everything else on the poster stay exactly as laid out. Only the first video of a poster moves; any
 * other video stays on its first frame.
 *
 * No library: the platform's MediaCodec decodes (frames come out as YUV images, converted here) and encodes (H.264),
 * and MediaMuxer writes the MP4 with the clip's own sound copied over.
 */
internal object FlexVideo {
    /** Output frame rate of an exported video. */
    const val FPS = 30

    /** Longest exported video; a longer clip is cut there. */
    const val MAX_US = 60_000_000L

    /** Encoders on many phones top out at 1080p, so a video poster's shorter side is at most this… */
    const val MAX_SHORT = 1080

    /** …and its longer side at most this. */
    const val MAX_LONG = 1920

    /** The video that moves in this poster (the first one its blocks use), or null for a still poster. */
    fun videoOf(spec: FlexSpec, content: FlexContent): String? =
        flexNeededImages(spec, content).firstOrNull { MediaFiles.isVideo(it) }

    fun durationUs(context: Context, uri: String): Long = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri.toUri())
            (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
        } finally {
            runCatching { r.release() }
        }
    }.getOrDefault(0L)

    /** [assets] with the picture of [uri] replaced by [frame]. */
    fun withFrame(assets: FlexAssets, uri: String, frame: Bitmap): FlexAssets =
        FlexAssets(assets.background, assets.images + (uri to frame.asImageBitmap()), assets.ready)

    /** The exported size for a poster [planW] × [planH] (card units) asked at [short]: capped for encoders, multiples of 16. */
    fun videoSize(planW: Float, planH: Float, short: Int): Pair<Int, Int> {
        var s = min(short, MAX_SHORT).toFloat() / min(planW, planH).coerceAtLeast(1f)
        val long = max(planW, planH) * s
        if (long > MAX_LONG) s *= MAX_LONG / long
        var w = align16(planW * s)
        var h = align16(planH * s)
        // Some encoders refuse sizes they should take; step down until one is accepted.
        repeat(6) {
            if (encoderTakes(w, h)) return w to h
            w = align16(w * 0.85f)
            h = align16(h * 0.85f)
        }
        return w to h
    }

    private fun align16(v: Float): Int = max(16, (v / 16f).toInt() * 16)

    private fun encoderTakes(w: Int, h: Int): Boolean = runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) } &&
                info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities?.isSizeSupported(w, h) == true
        }
    }.getOrDefault(true)

    /**
     * Writes the poster as an MP4 (H.264, [FPS] fps, the clip's sound) into the cache's shared folder and returns the
     * file, or null when it failed. [assets] must hold the video's first frame under [videoUri] (as loadFlexAssets
     * loads it); every frame is scaled to that picture's size. [onProgress] gets 0..1. Blocking: call off the main
     * thread; cancelling the calling coroutine is not checked, so keep the screen's busy state until it returns.
     */
    fun export(
        context: Context,
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        videoUri: String,
        short: Int,
        onProgress: (Float) -> Unit = {}
    ): File? {
        val still = assets.images[videoUri] ?: return null
        val plan = FlexPainter.plan(spec, content, assets)
        val (w, h) = videoSize(plan.width, plan.height, short)
        val durationUs = min(durationUs(context, videoUri), MAX_US).takeIf { it > 0 } ?: return null
        val file = FlexExport.newFile(context, "mp4") ?: return null
        var reader: VideoFrameReader? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            reader = VideoFrameReader(context, videoUri.toUri(), still.width, still.height)
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, (w.toLong() * h * FPS / 8).coerceIn(2_000_000L, 12_000_000L).toInt())
                setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder = enc
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            val mux = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            var videoTrack = -1
            var audio: AudioCopy? = null
            val info = MediaCodec.BufferInfo()

            // Takes whatever the encoder has finished; starts the muxer once the encoder's format is known.
            fun drain(endOfStream: Boolean) {
                while (true) {
                    val o = enc.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
                    when {
                        o == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrack = mux.addTrack(enc.outputFormat)
                            audio = AudioCopy.open(context, videoUri.toUri(), mux)
                            mux.start()
                            muxerStarted = true
                        }
                        o >= 0 -> {
                            val data = enc.getOutputBuffer(o)
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0 && muxerStarted && data != null) {
                                data.position(info.offset)
                                data.limit(info.offset + info.size)
                                mux.writeSampleData(videoTrack, data, info)
                            }
                            enc.releaseOutputBuffer(o, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }

            // Drawn at its own shape w wide, then stretched the few pixels to the encoder's multiple-of-16 height.
            val poster = Bitmap.createBitmap(w, (w * plan.height / plan.width).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val posterImage = poster.asImageBitmap()
            val frameOut = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(w * h)
            val scaler = Paint(Paint.FILTER_BITMAP_FLAG)
            val frames = (durationUs * FPS / 1_000_000L).toInt().coerceAtLeast(1)
            var current: Pair<Bitmap, Long>? = reader.next()
            var upcoming: Pair<Bitmap, Long>? = reader.next()
            var drawnFor: Bitmap? = null
            for (i in 0 until frames) {
                val t = i * 1_000_000L / FPS
                // Move on to the source frame showing at time t (duplicates or skips frames to make FPS).
                while (upcoming != null && upcoming.second <= t) {
                    current = upcoming
                    upcoming = reader.next()
                }
                val frame = current?.first ?: still.asAndroidBitmap()
                if (frame !== drawnFor) {
                    val c = ComposeCanvas(posterImage)
                    c.nativeCanvas.drawColor(Color.BLACK)
                    FlexPainter.draw(c, poster.width.toFloat(), spec, content, withFrame(assets, videoUri, frame), plan)
                    Canvas(frameOut).drawBitmap(poster, null, Rect(0, 0, w, h), scaler)
                    frameOut.getPixels(pixels, 0, w, 0, 0, w, h)
                    drawnFor = frame
                }
                var index: Int
                do {
                    index = enc.dequeueInputBuffer(10_000)
                    if (index < 0) drain(false)
                } while (index < 0)
                val image = enc.getInputImage(index) ?: error("encoder gave no input image")
                writeYuv(pixels, w, h, image)
                enc.queueInputBuffer(index, 0, w * h * 3 / 2, t, 0)
                drain(false)
                onProgress((i + 1).toFloat() / frames * 0.95f)
            }
            var end: Int
            do {
                end = enc.dequeueInputBuffer(10_000)
                if (end < 0) drain(false)
            } while (end < 0)
            enc.queueInputBuffer(end, 0, 0, frames * 1_000_000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drain(true)
            audio?.copy(durationUs)
            onProgress(1f)
            poster.recycle()
            frameOut.recycle()
            file
        } catch (t: Throwable) {
            Log.e(TAG, "Video export failed", t)
            file.delete()
            null
        } finally {
            runCatching { reader?.close() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    /** ARGB pixels into an encoder's YUV 4:2:0 input image (BT.601, limited range), whatever its plane layout. */
    private fun writeYuv(argb: IntArray, w: Int, h: Int, image: Image) {
        val planes = image.planes
        val yPlane = planes[0]
        val yBuf = yPlane.buffer
        val yRow = yPlane.rowStride
        val yPix = yPlane.pixelStride
        val row = ByteArray(w)
        for (y in 0 until h) {
            val base = y * w
            for (x in 0 until w) {
                val c = argb[base + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                row[x] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
            }
            if (yPix == 1) {
                yBuf.position(y * yRow)
                yBuf.put(row, 0, w)
            } else {
                for (x in 0 until w) yBuf.put(y * yRow + x * yPix, row[x])
            }
        }
        val u = planes[1]
        val v = planes[2]
        val uBuf: ByteBuffer = u.buffer
        val vBuf: ByteBuffer = v.buffer
        for (y in 0 until h / 2) {
            for (x in 0 until w / 2) {
                // Average of the 2 × 2 block.
                var r = 0
                var g = 0
                var b = 0
                for (dy in 0..1) for (dx in 0..1) {
                    val c = argb[(y * 2 + dy) * w + x * 2 + dx]
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
                r /= 4
                g /= 4
                b /= 4
                val cb = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                val cr = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                uBuf.put(y * u.rowStride + x * u.pixelStride, cb.toByte())
                vBuf.put(y * v.rowStride + x * v.pixelStride, cr.toByte())
            }
        }
    }
}

/**
 * Reads a video's frames in order, as bitmaps of exactly [outW] × [outH] (turned upright as the phone recorded it),
 * with their times in microseconds. Nearest-pixel scaling while converting, which is quick and fine at poster sizes.
 */
internal class VideoFrameReader(context: Context, uri: Uri, private val outW: Int, private val outH: Int) : Closeable {
    private val extractor = MediaExtractor()
    private val decoder: MediaCodec
    private val rotation: Int
    private var inputDone = false
    private var outputDone = false
    private val info = MediaCodec.BufferInfo()
    private val out = IntArray(outW * outH)

    init {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: error("no video track")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        rotation = runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            } finally {
                runCatching { r.release() }
            }
        }.getOrDefault(0).let { ((it % 360) + 360) % 360 }
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        decoder = MediaCodec.createDecoderByType(mime)
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        decoder.configure(format, null, null, 0)
        decoder.start()
    }

    /** The next frame and its time (µs), or null after the last one. */
    fun next(): Pair<Bitmap, Long>? {
        while (!outputDone) {
            if (!inputDone) {
                val i = decoder.dequeueInputBuffer(5_000)
                if (i >= 0) {
                    val buf = decoder.getInputBuffer(i) ?: error("no input buffer")
                    val n = extractor.readSampleData(buf, 0)
                    if (n < 0) {
                        decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = decoder.dequeueOutputBuffer(info, 5_000)
            if (o >= 0) {
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                val bitmap = if (info.size > 0) {
                    decoder.getOutputImage(o)?.use { toBitmap(it) }
                } else {
                    null
                }
                decoder.releaseOutputBuffer(o, false)
                if (bitmap != null) return bitmap to info.presentationTimeUs
            }
        }
        return null
    }

    private fun toBitmap(image: Image): Bitmap {
        val crop = image.cropRect
        val fw = crop.width()
        val fh = crop.height()
        val turned = rotation == 90 || rotation == 270
        val srcW = if (turned) fh else fw
        val srcH = if (turned) fw else fh
        val (yP, uP, vP) = image.planes.let { Triple(it[0], it[1], it[2]) }
        val yB = yP.buffer.bytes()
        val uB = uP.buffer.bytes()
        val vB = vP.buffer.bytes()
        val yRow = yP.rowStride
        val yPix = yP.pixelStride
        val uRow = uP.rowStride
        val uPix = uP.pixelStride
        val vRow = vP.rowStride
        val vPix = vP.pixelStride
        for (oy in 0 until outH) {
            val sy = oy * srcH / outH
            for (ox in 0 until outW) {
                val sx = ox * srcW / outW
                // Upright (sx, sy) back to the stored frame's (fx, fy).
                val fx: Int
                val fy: Int
                when (rotation) {
                    90 -> { fx = sy; fy = fh - 1 - sx }
                    180 -> { fx = fw - 1 - sx; fy = fh - 1 - sy }
                    270 -> { fx = fw - 1 - sy; fy = sx }
                    else -> { fx = sx; fy = sy }
                }
                val px = crop.left + fx
                val py = crop.top + fy
                val yv = (yB.getOrElse(py * yRow + px * yPix) { 16.toByte() }.toInt() and 0xFF) - 16
                val uv = (uB.getOrElse((py / 2) * uRow + (px / 2) * uPix) { (-128).toByte() }.toInt() and 0xFF) - 128
                val vv = (vB.getOrElse((py / 2) * vRow + (px / 2) * vPix) { (-128).toByte() }.toInt() and 0xFF) - 128
                val c = 298 * yv
                val r = ((c + 409 * vv + 128) shr 8).coerceIn(0, 255)
                val g = ((c - 100 * uv - 208 * vv + 128) shr 8).coerceIn(0, 255)
                val b = ((c + 516 * uv + 128) shr 8).coerceIn(0, 255)
                out[oy * outW + ox] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, outW, outH, Bitmap.Config.ARGB_8888)
    }

    private fun ByteBuffer.bytes(): ByteArray {
        val d = duplicate()
        d.rewind()
        return ByteArray(d.remaining()).also { d.get(it) }
    }

    override fun close() {
        runCatching { decoder.stop() }
        runCatching { decoder.release() }
        runCatching { extractor.release() }
    }
}

/** The clip's sound, copied unchanged into the exported MP4 (skipped when it has none or the muxer refuses it). */
private class AudioCopy(private val extractor: MediaExtractor, private val muxer: MediaMuxer, private val track: Int) {
    fun copy(untilUs: Long) {
        try {
            val buf = ByteBuffer.allocate(1 shl 20)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val n = extractor.readSampleData(buf, 0)
                if (n < 0 || extractor.sampleTime > untilUs) break
                info.set(0, n, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(track, buf, info)
                extractor.advance()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Couldn't copy the sound", t)
        } finally {
            runCatching { extractor.release() }
        }
    }

    companion object {
        /** Must be called before the muxer starts. */
        fun open(context: Context, uri: Uri, muxer: MediaMuxer): AudioCopy? = runCatching {
            val ex = MediaExtractor()
            ex.setDataSource(context, uri, null)
            val t = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            if (t == null) {
                ex.release()
                return@runCatching null
            }
            ex.selectTrack(t)
            val out = try {
                muxer.addTrack(ex.getTrackFormat(t))
            } catch (e: Throwable) {
                ex.release()
                throw e
            }
            AudioCopy(ex, muxer, out)
        }.onFailure { Log.w(TAG, "No sound in the export", it) }.getOrNull()
    }
}
