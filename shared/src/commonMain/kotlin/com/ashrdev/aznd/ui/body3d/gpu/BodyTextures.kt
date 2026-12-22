package com.ashrdev.aznd.ui.body3d.gpu

import androidx.compose.ui.graphics.ImageBitmap
import io.github.erkko68.filament.Engine
import io.github.erkko68.filament.Texture
import kotlin.math.ln
import kotlin.math.max

internal object BodyTextures {
    /** A 1x1 mid-grey texture. */
    fun solid(engine: Engine): Texture {
        val t = Texture.Builder().width(1).height(1).levels(1).sampler(Texture.Sampler.SAMPLER_2D)
            .format(Texture.InternalFormat.RGBA8).usage(Texture.Usage.DEFAULT).build(engine)
        val px = byteArrayOf(127, 127, 127, -1)
        t.setImage(engine, 0, Texture.PixelBufferDescriptor(px, px.size, Texture.Format.RGBA, Texture.Type.UBYTE))
        return t
    }

    /** An RGBA8 texture with a full mip chain, rows as they come from the image. */
    fun fromImage(engine: Engine, image: ImageBitmap): Texture {
        val w = image.width
        val h = image.height
        val px = IntArray(w * h)
        image.readPixels(px)
        val rgba = ByteArray(w * h * 4)
        for (i in px.indices) {
            val c = px[i]
            rgba[i * 4] = (c shr 16).toByte()
            rgba[i * 4 + 1] = (c shr 8).toByte()
            rgba[i * 4 + 2] = c.toByte()
            rgba[i * 4 + 3] = -1
        }
        val levels = (ln(max(w, h).toDouble()) / ln(2.0)).toInt() + 1
        val t = Texture.Builder().width(w).height(h).levels(levels).sampler(Texture.Sampler.SAMPLER_2D)
            .format(Texture.InternalFormat.RGBA8).usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE).build(engine)
        t.setImage(engine, 0, Texture.PixelBufferDescriptor(rgba, rgba.size, Texture.Format.RGBA, Texture.Type.UBYTE))
        t.generateMipmaps(engine)
        return t
    }
}
