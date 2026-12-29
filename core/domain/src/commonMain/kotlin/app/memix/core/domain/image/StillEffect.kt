package app.memix.core.domain.image

import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectDef
import app.memix.core.model.project.EffectTab
import app.memix.core.model.project.ImageEffect
import kotlin.math.max

/**
 * A video effect on a photo (L-62): the CPU twin the reference renders are made with ([EffectMath]), at the effect's reference time, so a photo and a
 * video get the same look and both phones run the same code.
 */
object StillEffect {
    /** Draws [effect] on [pixels] ([width] x [height] ARGB, not premultiplied), in place; an id this build doesn't know changes nothing. */
    suspend fun apply(effect: ImageEffect, pixels: IntArray, width: Int, height: Int) {
        val def = EffectCatalog.of(effect.id) ?: return
        if (effect.intensity <= 0f) return
        suspend fun draw(target: IntArray) = EffectMath.apply(def.id, effect.intensity, def.refTimeUs, target, width, height, spot = effect.spot)
        if (!def.movesPixels || pixels.all { it ushr ALPHA_SHIFT == FULL }) return draw(pixels)
        // A cut-out: the effects know only opaque pictures, so the colors (over black) and the alpha (as a gray picture) are drawn each, and put together again.
        val alpha = IntArray(pixels.size) { i -> (pixels[i] ushr ALPHA_SHIFT).let { EffectPixels.OPAQUE or (it shl 16) or (it shl 8) or it } }
        for (i in pixels.indices) pixels[i] = scaled(pixels[i], pixels[i] ushr ALPHA_SHIFT, FULL) or EffectPixels.OPAQUE
        draw(pixels)
        draw(alpha)
        for (i in pixels.indices) {
            // The three channels part only where an effect pulls the colors apart.
            val cover = max((alpha[i] shr 16) and FULL, max((alpha[i] shr 8) and FULL, alpha[i] and FULL))
            pixels[i] = if (cover == 0) 0 else (cover shl ALPHA_SHIFT) or scaled(pixels[i], FULL, cover)
        }
    }

    // The effects that take a pixel from somewhere else: there the see-through parts have to move along.
    private val EffectDef.movesPixels: Boolean get() = tab == EffectTab.WARP || tab == EffectTab.BLUR || (tab == EffectTab.GLITCH && id != "static")

    // The colors of [argb] times [by] / [over], without its alpha.
    private fun scaled(argb: Int, by: Int, over: Int): Int {
        fun channel(shift: Int) = ((((argb shr shift) and FULL) * by + over / 2) / over).coerceAtMost(FULL) shl shift
        return channel(16) or channel(8) or channel(0)
    }

    private const val ALPHA_SHIFT = 24
    private const val FULL = 255
}
