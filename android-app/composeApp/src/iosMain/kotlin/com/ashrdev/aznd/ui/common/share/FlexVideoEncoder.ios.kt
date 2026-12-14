package com.ashrdev.aznd.ui.common.share

// iOS: video posters are exported as stills (no AVAssetWriter encoder yet), so the UI offers no video export.
private object IosFlexVideoEncoder : FlexVideoEncoder {
    override val supported: Boolean get() = false
    override val maxShort: Int get() = 1080
    override fun videoOf(spec: FlexSpec, content: FlexContent): String? = null
    override fun videoSize(planW: Float, planH: Float, short: Int): Pair<Int, Int> {
        val s = minOf(short, maxShort).toFloat() / minOf(planW, planH).coerceAtLeast(1f)
        fun align16(v: Float) = maxOf(16, (v / 16f).toInt() * 16)
        return align16(planW * s) to align16(planH * s)
    }
    override fun openFrames(videoUri: String, outW: Int, outH: Int): FlexVideoFrames? = null

    override fun export(
        spec: FlexSpec,
        content: FlexContent,
        assets: FlexAssets,
        videoUri: String,
        short: Int,
        onProgress: (Float) -> Unit
    ): String? = null
}

actual fun flexVideoEncoder(): FlexVideoEncoder = IosFlexVideoEncoder
