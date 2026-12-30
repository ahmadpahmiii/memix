package app.memix.core.domain.image

import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.PhotoLight
import app.memix.core.model.project.toShown
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * New light on a photo (L-66), with no depth from a camera and no model: a head is an egg with a nose, eye sockets, cheeks, lips and a chin on it, put where the face's lines are, the body under it
 * a round pillar that fades out to the sides, and everything else a flat wall. Each lamp stands a little in front of the photo. What it adds is smooth, so it is worked out on a coarse grid, the same
 * one at every size, and multiplied into the photo in linear light: the photo's own detail stays.
 */
internal object LightMath {
    /** Lights [pixels] ([width] x [height] ARGB, not premultiplied), the picture [edit] shows after its crop and turns, in place. */
    suspend fun apply(light: PhotoLight, edit: ImageEdit, pixels: IntArray, width: Int, height: Int, checkCancelled: () -> Unit = {}) {
        val heads = light.faces.map { FaceLines(it, edit, width, height) }.filter { it.isUsable }.map(::Head)
        val columns = gridOf(width, max(width, height))
        val rows = gridOf(height, max(width, height))
        val gains = FloatArray((columns + 1) * (rows + 1) * CHANNELS)
        val lamps = lampsOf(light, edit, heads, width, height)
        val room = (1f - light.dark).coerceIn(0f, 1f).pow(DARK_CURVE)
        EffectPixels.forRows(rows + 1) { band ->
            // How far the picture bends away from the camera across and down, and how much of it is a person here.
            val tilt = FloatArray(3)
            for (row in band) for (column in 0..columns) {
                val x = column * width.toFloat() / columns
                val y = row * height.toFloat() / rows
                tilt.fill(0f)
                for (head in heads) head.addTilt(x, y, tilt)
                val steep = hypot(tilt[0], tilt[1])
                if (steep > STEEPEST) for (axis in 0..1) tilt[axis] *= STEEPEST / steep
                val facing = sqrt(1f - min(steep, STEEPEST).pow(2))
                val at = (row * (columns + 1) + column) * CHANNELS
                for (channel in 0 until CHANNELS) gains[at + channel] = room
                for (lamp in lamps) lamp.addTo(gains, at, x, y, tilt[0], tilt[1], facing, tilt[2])
            }
        }
        checkCancelled()
        EffectPixels.forRows(height) { band ->
            val gain = FloatArray(CHANNELS)
            for (y in band) for (x in 0 until width) {
                val gx = (x + 0.5f) * columns / width
                val gy = (y + 0.5f) * rows / height
                val left = min(gx.toInt(), columns - 1)
                val top = min(gy.toInt(), rows - 1)
                val tx = gx - left
                val ty = gy - top
                val a = (top * (columns + 1) + left) * CHANNELS
                val c = a + (columns + 1) * CHANNELS
                for (channel in 0 until CHANNELS) {
                    val above = gains[a + channel] + (gains[a + CHANNELS + channel] - gains[a + channel]) * tx
                    val below = gains[c + channel] + (gains[c + CHANNELS + channel] - gains[c + channel]) * tx
                    gain[channel] = above + (below - above) * ty
                }
                val i = y * width + x
                val p = pixels[i]
                pixels[i] = (p and OPAQUE) or (lit((p shr 16) and 0xFF, gain[0]) shl 16) or (lit((p shr 8) and 0xFF, gain[1]) shl 8) or lit(p and 0xFF, gain[2])
            }
        }
    }

    // A share of light on one color: less is plain darker, more goes up to white without ever clipping.
    private fun lit(value: Int, gain: Float): Int {
        val before = LINEAR[value]
        val after = if (gain <= 1f) before * gain else before * gain / (1f + before * (gain - 1f))
        return GAMMA[(after * (GAMMA.size - 1) + 0.5f).toInt().coerceIn(0, GAMMA.size - 1)].toInt() and 0xFF
    }

    // The same grid at every size of the picture, so the editor and the file show the same light.
    private fun gridOf(side: Int, longSide: Int) = ceil(GRID * side / longSide.toFloat()).toInt().coerceAtLeast(2)

    private fun lampsOf(light: PhotoLight, edit: ImageEdit, heads: List<Head>, width: Int, height: Int): List<LitLamp> {
        val shortSide = min(width, height).toFloat()
        val reach = shortSide * (NEAREST + (FARTHEST - NEAREST) * light.reach * light.reach)
        // About half a face's height in front of the photo, so a lamp at its side lights one cheek and leaves the other.
        val before = heads.maxOfOrNull { it.high * BEFORE } ?: (shortSide * FLAT_DISTANCE)
        return light.lamps.map { lamp ->
            val (x, y) = edit.toShown(listOf(lamp.x, lamp.y), width, height).let { it[0] to it[1] }
            LitLamp(x, y, before, reach, light.strength * BRIGHTEST, lamp.color.argb)
        }
    }

    private class LitLamp(private val x: Float, private val y: Float, private val before: Float, private val reach: Float, strength: Float, argb: Long) {
        private val color = FloatArray(CHANNELS) { LINEAR[((argb shr (16 - 8 * it)) and 0xFF).toInt()] * strength }

        fun addTo(gains: FloatArray, at: Int, px: Float, py: Float, tiltX: Float, tiltY: Float, facing: Float, person: Float) {
            val dx = x - px
            val dy = y - py
            val away = dx * dx + dy * dy
            val long = sqrt(away + before * before)
            val falls = fallsOn((dx * tiltX + dy * tiltY + before * facing) / long)
            // Beside a head the wall is lit like the rest of the wall, or a ring would show where the head is only guessed.
            val onWall = fallsOn(before / long)
            val share = exp(-away / (reach * reach)) * (onWall + (falls - onWall) * person)
            for (channel in 0 until CHANNELS) gains[at + channel] += color[channel] * share
        }

        // Wrapped round a little, as from a lamp with a shade: a hard edge would look drawn.
        private fun fallsOn(cosine: Float): Float = ((cosine + WRAP).coerceAtLeast(0f) / (1f + WRAP)).let { it * it }
    }

    /** How the head and the body under it bend away from the camera, in the face's own directions. */
    private class Head(private val on: FaceLines) {
        val high = on.halfHeight
        private val wide = on.halfWidth
        private val middle = on.at(0f, 0f)

        // The nose of a head that looks to the side stands beside the middle of its outline: so does the point that faces the camera.
        private val lookX = (acrossOf(on.nose.middle) / wide * LOOK).coerceIn(-0.5f, 0.5f)
        private val bridge = Place((on.eyes[0].middle.x + on.eyes[1].middle.x) / 2, (on.eyes[0].middle.y + on.eyes[1].middle.y) / 2)
        private val bridgeX = acrossOf(bridge)
        private val bridgeY = downOf(bridge)
        private val tipX = acrossOf(on.nose.middle)
        private val tipY = downOf(on.nose.middle)
        private val bumps = buildList {
            for (eye in on.eyes) {
                val x = acrossOf(eye.middle)
                val y = downOf(eye.middle)
                add(Bump(x, y, 0.24f * high, 0.13f * high, -0.075f * high))
                add(Bump(x + (x - bridgeX) * 0.25f, y + 0.36f * high, 0.24f * high, 0.2f * high, 0.07f * high))
            }
            val lipsX = acrossOf(on.lips.middle)
            val lipsY = downOf(on.lips.middle)
            add(Bump(lipsX, lipsY, 0.22f * high, 0.09f * high, 0.04f * high))
            add(Bump(lipsX, lipsY + 0.17f * high, 0.2f * high, 0.06f * high, -0.03f * high))
            add(Bump(lipsX, (lipsY + 0.17f * high + high) / 2 + 0.05f * high, 0.18f * high, 0.13f * high, 0.06f * high))
        }

        private fun acrossOf(at: Place) = (at.x - middle.x) * on.acrossX + (at.y - middle.y) * on.acrossY
        private fun downOf(at: Place) = (at.x - middle.x) * on.downX + (at.y - middle.y) * on.downY

        fun addTilt(x: Float, y: Float, tilt: FloatArray) {
            val at = Place(x, y)
            val across = acrossOf(at)
            val down = downOf(at)
            var tiltAcross = 0f
            var tiltDown = 0f
            // The egg: the ears and the hair are outside the face's line. Past them it goes flat at once, or the wall behind would get a ring of light.
            val u = (across / (SIDES * wide)).let { (it - lookX) / if (it > lookX) 1f - lookX else 1f + lookX }
            val v = down / (if (down < 0f) HAIR * high else high)
            val r = sqrt(u * u + v * v)
            tilt[2] = max(tilt[2], 1f - EffectPixels.smoothstep(0.9f, 1.08f, r))
            if (r < EGG_ENDS) {
                val bend = EGG_BEND * (1f - EffectPixels.smoothstep(1f, EGG_ENDS, r)) * if (r > 1f) 1f / r else 1f
                tiltAcross += u * bend
                tiltDown += v * bend
                val onFace = 1f - EffectPixels.smoothstep(0.85f, 1.05f, r)
                if (onFace > 0f) {
                    val step = 0.012f * high
                    val here = heightAt(across, down)
                    tiltAcross -= onFace * (heightAt(across + step, down) - here) / step
                    tiltDown -= onFace * (heightAt(across, down + step) - here) / step
                }
            }
            // The body.
            val under = EffectPixels.smoothstep(1.15f, 2f, down / high)
            val side = abs(across) / (BODY * high)
            if (under > 0f && side < BODY_ENDS) {
                val body = under * (1f - EffectPixels.smoothstep(1f, BODY_ENDS, side))
                tilt[2] = max(tilt[2], body)
                tiltAcross += body * BODY_BEND * across / (BODY * high)
                tiltDown -= body * CHEST
            }
            tilt[0] += tiltAcross * on.acrossX + tiltDown * on.downX
            tilt[1] += tiltAcross * on.acrossY + tiltDown * on.downY
        }

        // How far the skin stands out from the egg here.
        private fun heightAt(across: Float, down: Float): Float {
            val long = hypot(tipX - bridgeX, tipY - bridgeY).coerceAtLeast(1f)
            val alongX = (tipX - bridgeX) / long
            val alongY = (tipY - bridgeY) / long
            val along = ((across - bridgeX) * alongX + (down - bridgeY) * alongY) / long
            val beside = ((down - bridgeY) * alongX - (across - bridgeX) * alongY) / (0.13f * high)
            // Higher towards the tip, and gone soon after it.
            val ridge = if (along <= 1f) EffectPixels.smoothstep(-0.25f, 1f, along) else exp(-((along - 1f) * long / (0.09f * high)).pow(2))
            var sum = 0.14f * high * ridge * exp(-beside * beside)
            for (bump in bumps) sum += bump.at(across, down)
            return sum
        }
    }

    private class Bump(private val x: Float, private val y: Float, private val wide: Float, private val high: Float, private val up: Float) {
        fun at(across: Float, down: Float): Float {
            val u = (across - x) / wide
            val v = (down - y) / high
            val far = u * u + v * v
            return if (far > 9f) 0f else up * exp(-far)
        }
    }

    private val LINEAR = FloatArray(256) { (it / 255f).let { v -> if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f) } }
    private val GAMMA = ByteArray(8192) { ((it / 8191f).let { v -> if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f } * 255f + 0.5f).toInt().toByte() }

    private const val OPAQUE = 0xFF000000.toInt()
    private const val CHANNELS = 3
    private const val GRID = 384f
    private const val DARK_CURVE = 1.6f
    private const val BRIGHTEST = 4f
    private const val WRAP = 0.55f
    private const val NEAREST = 0.35f
    private const val FARTHEST = 2.2f
    private const val FLAT_DISTANCE = 0.3f
    private const val BEFORE = 1.2f
    private const val STEEPEST = 0.96f
    private const val LOOK = 0.8f
    private const val SIDES = 1.15f
    private const val HAIR = 1.3f
    private const val EGG_BEND = 0.85f
    private const val EGG_ENDS = 1.15f
    private const val BODY = 1.5f
    private const val BODY_BEND = 0.65f
    private const val BODY_ENDS = 1.7f
    private const val CHEST = 0.12f
}
