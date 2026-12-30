package app.memix.core.domain.project

import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimationCatalog as C
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * How a caption animates, and since L-43 a clip, an overlay and a sticker (P4-11; spec docs/ux/specs/P4-11-text-animations-and-looks.md → Rules behind the layer): one pure function of the caption's own time.
 * The preview, a seek and the export all call it, so the same frame is the same picture. It never re-lays-out the words: it gives a transform about the
 * block's center, an alpha and, for Typewriter and Erase, how many whole grapheme clusters show. Allocation-free: it fills a frame the caller keeps.
 */

/**
 * How far a slide travels, in shares of the canvas's shorter side. Words and small pictures come from [Near] by, fading; a clip that fills the frame comes in whole from
 * the edge ([across] and [down] are then the canvas's own sides) and doesn't fade (L-43).
 */
class SlideReach(val across: Float, val down: Float, val fades: Boolean) {
    companion object {
        val Near = SlideReach(C.SLIDE_SHARE, C.SLIDE_SHARE, fades = true)
    }
}

/**
 * What an animation does to a caption at one moment, on top of its static or keyframed look. Offsets are shares of the canvas's shorter side (so every
 * output size agrees), [scale] multiplies the caption's own, [rotationDegrees] adds to it clockwise, [alpha] is the whole group's, and [revealCount] is
 * how many user-perceived characters show, or [REVEAL_ALL]. Mutable on purpose: the overlay owns one per caption and refills it every frame.
 */
class TextAnimationFrame {
    var offsetXShare = 0f
        private set
    var offsetYShare = 0f
        private set
    var scale = 1f
        private set
    var rotationDegrees = 0f
        private set
    var alpha = 1f
        private set
    var revealCount = REVEAL_ALL
        private set

    /** True when nothing changes: the caption draws as if it had no animation. */
    val isIdentity: Boolean get() = offsetXShare == 0f && offsetYShare == 0f && scale == 1f && rotationDegrees == 0f && alpha == 1f && revealCount == REVEAL_ALL

    fun setIdentity() {
        offsetXShare = 0f
        offsetYShare = 0f
        scale = 1f
        rotationDegrees = 0f
        alpha = 1f
        revealCount = REVEAL_ALL
    }

    fun copyFrom(other: TextAnimationFrame) {
        offsetXShare = other.offsetXShare
        offsetYShare = other.offsetYShare
        scale = other.scale
        rotationDegrees = other.rotationDegrees
        alpha = other.alpha
        revealCount = other.revealCount
    }

    /** Exactly equal to [other]: the overlay redraws only when this is false. */
    fun sameAs(other: TextAnimationFrame): Boolean =
        offsetXShare == other.offsetXShare && offsetYShare == other.offsetYShare && scale == other.scale &&
            rotationDegrees == other.rotationDegrees && alpha == other.alpha && revealCount == other.revealCount

    /**
     * Fills this frame for a caption [lengthUs] long, [timeUs] after its start. [clusterCount] is how many user-perceived characters the words have and
     * [seed] separates one caption's Shake from another's (the item id's hash). In and Out are cut to fit the length ([effectiveLengths]); the loop runs the whole span.
     */
    fun evaluate(
        animIn: TextAnim?, animOut: TextAnim?, animLoop: TextAnim?, loopOffsetUs: Long, lengthUs: Long, clusterCount: Int, seed: Int, timeUs: Long, reach: SlideReach = SlideReach.Near,
    ) {
        setIdentity()
        if (animIn == null && animOut == null && animLoop == null) return
        if (animLoop != null) applyLoop(animLoop, timeUs + loopOffsetUs, seed)
        val inUs = effectiveInUs(animIn, animOut, lengthUs)
        val outUs = effectiveOutUs(animIn, animOut, lengthUs)
        if (animIn != null && inUs > 0) {
            val p = (timeUs.toDouble() / inUs).coerceIn(0.0, 1.0)
            if (p < 1.0) applyIn(animIn.id, p, clusterCount, reach)
        }
        if (animOut != null && outUs > 0) {
            val q = ((timeUs - (lengthUs - outUs)).toDouble() / outUs).coerceIn(0.0, 1.0)
            if (q > 0.0) applyOut(animOut.id, q, clusterCount, reach)
        }
    }

    private fun applyIn(id: String, p: Double, clusterCount: Int, reach: SlideReach) {
        when (id) {
            C.IN_FADE -> alpha *= easeOut(p).toFloat()
            C.IN_POP -> {
                val grow = C.POP_GROW_SHARE.toDouble()
                scale *= if (p < grow) (C.POP_OVERSHOOT * easeOut(p / grow)).toFloat() else (C.POP_OVERSHOOT + (1.0 - C.POP_OVERSHOOT) * smooth((p - grow) / (1.0 - grow))).toFloat()
                alpha *= min(1.0, p / C.POP_FADE_SHARE).toFloat()
            }
            C.IN_SLIDE_UP -> slideIn(0f, reach.down, p, reach)
            C.IN_SLIDE_DOWN -> slideIn(0f, -reach.down, p, reach)
            C.IN_SLIDE_LEFT -> slideIn(reach.across, 0f, p, reach)
            C.IN_SLIDE_RIGHT -> slideIn(-reach.across, 0f, p, reach)
            C.IN_DROP -> {
                offsetYShare += (-C.DROP_SHARE * (1.0 - bounce(p))).toFloat()
                alpha *= min(1.0, p / C.DROP_FADE_SHARE).toFloat()
            }
            C.IN_ZOOM -> {
                scale *= (C.ZOOM_SCALE + (1.0 - C.ZOOM_SCALE) * easeOut(p)).toFloat()
                alpha *= min(1.0, p / C.ZOOM_FADE_SHARE).toFloat()
            }
            C.IN_SPIN -> {
                val rest = 1.0 - easeOut(p)
                rotationDegrees -= (C.SPIN_DEGREES * rest).toFloat()
                scale *= (1.0 - rest).toFloat()
            }
            C.IN_TYPEWRITER -> revealCount = floor(clusterCount * p).toInt()
        }
    }

    private fun slideIn(fromX: Float, fromY: Float, p: Double, reach: SlideReach) {
        val rest = 1.0 - easeOut(p)
        offsetXShare += (fromX * rest).toFloat()
        offsetYShare += (fromY * rest).toFloat()
        if (reach.fades) alpha *= easeOut(p).toFloat()
    }

    private fun applyOut(id: String, q: Double, clusterCount: Int, reach: SlideReach) {
        val moved = easeIn(q)
        when (id) {
            C.OUT_FADE -> alpha *= (1.0 - moved).toFloat()
            C.OUT_SHRINK -> scale *= (1.0 - moved).toFloat()
            C.OUT_SLIDE_UP -> slideOut(0f, -reach.down, moved, reach)
            C.OUT_SLIDE_DOWN -> slideOut(0f, reach.down, moved, reach)
            C.OUT_SLIDE_LEFT -> slideOut(-reach.across, 0f, moved, reach)
            C.OUT_SLIDE_RIGHT -> slideOut(reach.across, 0f, moved, reach)
            C.OUT_FALL -> {
                offsetYShare += (C.FALL_SHARE * q * q).toFloat()
                alpha *= (1.0 - max(0.0, (q - C.FALL_FADE_FROM) / (1.0 - C.FALL_FADE_FROM))).toFloat()
            }
            C.OUT_ZOOM -> {
                scale *= (1.0 + (C.ZOOM_SCALE - 1.0) * moved).toFloat()
                alpha *= min(1.0, (1.0 - q) / C.ZOOM_FADE_SHARE).toFloat()
            }
            C.OUT_SPIN -> {
                rotationDegrees += (C.SPIN_DEGREES * moved).toFloat()
                scale *= (1.0 - moved).toFloat()
            }
            C.OUT_ERASE -> revealCount = ceil(clusterCount * (1.0 - q)).toInt()
        }
    }

    private fun slideOut(toX: Float, toY: Float, moved: Double, reach: SlideReach) {
        offsetXShare += (toX * moved).toFloat()
        offsetYShare += (toY * moved).toFloat()
        if (reach.fades) alpha *= (1.0 - moved).toFloat()
    }

    private fun applyLoop(loop: TextAnim, loopTimeUs: Long, seed: Int) {
        if (loop.id == C.LOOP_SHAKE) return applyShake(loopTimeUs, seed)
        if (loop.durationUs <= 0) return
        val cycles = loopTimeUs.toDouble() / loop.durationUs
        val phase = cycles - floor(cycles)
        val turn = 2.0 * PI * phase
        when (loop.id) {
            C.LOOP_PULSE -> scale *= (1.0 + C.PULSE_AMPLITUDE * (1.0 - cos(turn))).toFloat()
            C.LOOP_WOBBLE -> rotationDegrees += (C.WOBBLE_DEGREES * sin(turn)).toFloat()
            C.LOOP_BOUNCE -> offsetYShare += (-C.BOUNCE_SHARE * abs(sin(PI * phase))).toFloat()
            C.LOOP_FLOAT -> offsetYShare += (C.FLOAT_SHARE * sin(turn)).toFloat()
            C.LOOP_SPIN -> rotationDegrees += (FULL_TURN * phase).toFloat()
            C.LOOP_BLINK -> alpha *= (1.0 - C.BLINK_DEPTH * (0.5 - 0.5 * cos(turn))).toFloat()
        }
    }

    // A jitter drawn from a hash of the 1/30 s slot and the caption, never a live random number: a seek and the export see the same frame. Slot 0 is at rest.
    private fun applyShake(loopTimeUs: Long, seed: Int) {
        val slot = loopTimeUs * C.SHAKE_SLOTS_PER_SECOND / MICROS_PER_SECOND
        if (slot <= 0L) return
        offsetXShare += C.SHAKE_SHARE * hashedUnit(seed, slot, SALT_X)
        offsetYShare += C.SHAKE_SHARE * hashedUnit(seed, slot, SALT_Y)
    }

    companion object {
        /** [revealCount] when every character shows. */
        const val REVEAL_ALL = -1

        private const val MICROS_PER_SECOND = 1_000_000L
        private const val FULL_TURN = 360.0
        private const val SALT_X = 0x1F3D5B79
        private const val SALT_Y = 0x2E5C7A93

        /**
         * In and Out as they play in a caption [lengthUs] long: the stored values, each cut by the same share when together they don't fit, so the two never overlap
         * (spec → Windows). The stored values are untouched, so they come back when the caption grows.
         */
        fun effectiveInUs(animIn: TextAnim?, animOut: TextAnim?, lengthUs: Long): Long {
            val inUs = max(0L, animIn?.durationUs ?: 0L)
            val outUs = max(0L, animOut?.durationUs ?: 0L)
            if (inUs + outUs <= lengthUs || inUs + outUs == 0L) return inUs
            return (inUs.toDouble() * lengthUs / (inUs + outUs)).toLong()
        }

        /** See [effectiveInUs]. */
        fun effectiveOutUs(animIn: TextAnim?, animOut: TextAnim?, lengthUs: Long): Long {
            val inUs = max(0L, animIn?.durationUs ?: 0L)
            val outUs = max(0L, animOut?.durationUs ?: 0L)
            if (inUs + outUs <= lengthUs || inUs + outUs == 0L) return outUs
            return (outUs.toDouble() * lengthUs / (inUs + outUs)).toLong()
        }

        private fun easeOut(x: Double): Double = bezierProgress(C.easeOut[0].toDouble(), C.easeOut[1].toDouble(), C.easeOut[2].toDouble(), C.easeOut[3].toDouble(), x)
        private fun easeIn(x: Double): Double = bezierProgress(C.easeIn[0].toDouble(), C.easeIn[1].toDouble(), C.easeIn[2].toDouble(), C.easeIn[3].toDouble(), x)
        private fun smooth(x: Double): Double = bezierProgress(C.smooth[0].toDouble(), C.smooth[1].toDouble(), C.smooth[2].toDouble(), C.smooth[3].toDouble(), x)

        // The standard four-segment ease-out bounce (easings.net).
        private fun bounce(x: Double): Double {
            val n = 7.5625
            val d = 2.75
            return when {
                x < 1 / d -> n * x * x
                x < 2 / d -> (x - 1.5 / d).let { n * it * it + 0.75 }
                x < 2.5 / d -> (x - 2.25 / d).let { n * it * it + 0.9375 }
                else -> (x - 2.625 / d).let { n * it * it + 0.984375 }
            }
        }

        // An integer hash (xorshift-multiply) mapped to -1..1.
        private fun hashedUnit(seed: Int, slot: Long, salt: Int): Float {
            var h = seed * HASH_A + slot.toInt() * HASH_B + (slot ushr 32).toInt() * HASH_C + salt
            h = h xor (h ushr 16)
            h *= HASH_D
            h = h xor (h ushr 15)
            h *= HASH_E
            h = h xor (h ushr 16)
            return ((h and HASH_MASK).toFloat() / HASH_MASK) * 2f - 1f
        }

        private const val HASH_A = -1640531535 // 0x9E3779B1
        private const val HASH_B = -2048144789 // 0x85EBCA6B
        private const val HASH_C = -1028477387 // 0xC2B2AE35
        private const val HASH_D = 0x7FEB352D
        private const val HASH_E = -2073254261 // 0x846CA68B
        private const val HASH_MASK = 0xFFFFFF
    }
}
