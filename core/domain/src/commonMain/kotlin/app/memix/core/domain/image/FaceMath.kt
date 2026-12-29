package app.memix.core.domain.image

import app.memix.core.model.project.FaceEdit
import app.memix.core.model.project.FacePart
import app.memix.core.model.project.FaceShape
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.toShown
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The Face tool on a photo's pixels (L-17 funny faces, L-60 retouch): first the colors of a face ([FaceRetouch]), then its shape. Plain Kotlin, so both
 * phones and the desktop checks draw the same.
 *
 * A shape slider is one smooth pull around a place on the face that fades to nothing at its edge: a pixel looks up where it came from, and none of the
 * pulls can fold the picture over itself.
 */
internal object FaceMath {
    /** The colors of [edit]'s faces on [pixels] ([width] x [height] ARGB, not premultiplied), the picture it shows after its crop and turns, in place. */
    suspend fun retouch(edit: ImageEdit, pixels: IntArray, width: Int, height: Int, checkCancelled: () -> Unit = {}) =
        edit.forFaces(width, height, checkCancelled) { face, lines -> FaceRetouch.apply(face, lines, pixels, width, height) }

    /** Their shapes, after [retouch] and the light ([LightMath]): the light bends with the face it falls on. */
    suspend fun reshape(edit: ImageEdit, pixels: IntArray, width: Int, height: Int, checkCancelled: () -> Unit = {}) =
        edit.forFaces(width, height, checkCancelled) { face, lines -> pull(pullsOf(face, lines), pixels, width, height) }

    private inline fun ImageEdit.forFaces(width: Int, height: Int, checkCancelled: () -> Unit, draw: (FaceEdit, FaceLines) -> Unit) {
        for (face in faces) {
            checkCancelled()
            val lines = FaceLines(face.shape, this, width, height)
            if (lines.isUsable) draw(face, lines)
        }
    }

    // The pulls of a face in the order a point goes back through them: the whole head first, as if the eyes, nose and mouth were changed before it.
    private fun pullsOf(face: FaceEdit, on: FaceLines): List<Pull> = buildList {
        fun amount(part: FacePart, use: (Float) -> Unit) = face.amountOf(part).let { if (it != 0f) use(it) }
        val a = on.halfWidth
        val b = on.halfHeight
        // From the neck up, so the shoulders stay.
        amount(FacePart.HEAD) { add(grow(on.at(0f, 0.55f * b), on, 3.1f * a, 3.1f * a, share(it, 0.5f, 0.9f), share(it, 0.5f, 0.9f))) }
        amount(FacePart.WIDTH) { add(grow(on.at(0f, 0f), on, 2.1f * a, 2.1f * b, share(it, 0.5f, 0.8f), 0f)) }
        amount(FacePart.LENGTH) { add(grow(on.at(0f, 0f), on, 1.9f * a, 2.3f * b, 0f, share(it, 0.5f, 0.8f))) }
        amount(FacePart.FOREHEAD) { add(grow(on.at(0f, -0.8f * b), on, 1.7f * a, 0.78f * b, share(it, 0.35f, 0.5f), share(it, 0.65f, 0.9f))) }
        amount(FacePart.JAW) { add(grow(on.at(0f, 0.62f * b), on, 1.75f * a, 0.95f * b, share(it, 0.5f, 0.7f), 0f)) }
        amount(FacePart.EYES) { for (eye in on.eyes) add(grow(eye.middle, on, 2.5f * eye.halfWidth, 2.5f * eye.halfWidth, share(it, 0.6f, 0.8f), share(it, 0.6f, 0.8f))) }
        amount(FacePart.NOSE) { add(grow(on.nose.middle, on, 2.1f * on.nose.halfWidth, 2.1f * on.nose.halfWidth, share(it, 0.6f, 0.9f), share(it, 0.6f, 0.9f))) }
        amount(FacePart.MOUTH) { add(grow(on.lips.middle, on, 1.7f * on.lips.halfWidth, 1.3f * on.lips.halfWidth, share(it, 0.6f, 0.9f), share(it, 0.6f, 0.9f))) }
        amount(FacePart.SMILE) { add(Pull(on.lips.middle, on, 2.3f * on.lips.halfWidth, 1.4f * on.lips.halfWidth, 0f, 0f, it * 1.4f * on.lips.halfWidth, on.lips.halfWidth)) }
    }

    // A slider's share of a pull: [bigger] at 1, [smaller] at -1.
    private fun share(amount: Float, bigger: Float, smaller: Float) = if (amount > 0f) amount * bigger else amount * smaller

    /** Pictures the part around [middle] bigger by [growX] across the face and [growY] down it (below 0: smaller), fading out [reachX] and [reachY] away. */
    private fun grow(middle: Place, on: FaceLines, reachX: Float, reachY: Float, growX: Float, growY: Float) = Pull(middle, on, reachX, reachY, growX, growY)

    /** See [grow]; [bendPx] lifts what is [bendWidth] to each side of the middle by about a third of that many pixels, and lowers the middle a little: a smile. */
    private class Pull(private val middle: Place, on: FaceLines, private val reachX: Float, private val reachY: Float, private val growX: Float, private val growY: Float, private val bendPx: Float = 0f, private val bendWidth: Float = 1f) {
        private val acrossX = on.acrossX
        private val acrossY = on.acrossY
        private val downX = on.downX
        private val downY = on.downY
        private val reach = max(reachX, reachY)
        val left get() = middle.x - reach
        val top get() = middle.y - reach
        val right get() = middle.x + reach
        val bottom get() = middle.y + reach

        /** Moves [at] (x, y) to where its pixel comes from. */
        fun goBack(at: FloatArray) {
            val dx = at[0] - middle.x
            val dy = at[1] - middle.y
            val across = dx * acrossX + dy * acrossY
            val down = dx * downX + dy * downY
            val far = (across / reachX) * (across / reachX) + (down / reachY) * (down / reachY)
            if (far >= 1f) return
            val strength = (1f - far) * (1f - far)
            val byX = -across * growX * strength
            var byY = -down * growY * strength
            if (bendPx != 0f) byY += bendPx * (0.85f - exp(-1.2f * (across / bendWidth) * (across / bendWidth))) * strength
            at[0] += byX * acrossX + byY * downX
            at[1] += byX * acrossY + byY * downY
        }
    }

    // [to], where the pixel at [from] comes from, held back near the edge it moves towards: a smaller head leaves room there, and what is beside it stretches to fill it.
    private fun inside(from: Float, to: Float, length: Float): Float {
        val room = if (to > from) length - from else from
        return from + (to - from) * room / hypot(room, to - from)
    }

    private suspend fun pull(pulls: List<Pull>, pixels: IntArray, width: Int, height: Int) {
        if (pulls.isEmpty()) return
        val left = pulls.minOf { it.left }.toInt().coerceIn(0, width)
        val right = (pulls.maxOf { it.right }.toInt() + 1).coerceIn(left, width)
        val top = pulls.minOf { it.top }.toInt().coerceIn(0, height)
        val bottom = (pulls.maxOf { it.bottom }.toInt() + 1).coerceIn(top, height)
        if (left == right || top == bottom) return
        val source = pixels.copyOf()
        EffectPixels.forRows(bottom - top) { rows ->
            val at = FloatArray(2)
            for (row in rows) {
                val y = top + row
                for (x in left until right) {
                    at[0] = x + 0.5f
                    at[1] = y + 0.5f
                    for (pull in pulls) pull.goBack(at)
                    if (at[0] == x + 0.5f && at[1] == y + 0.5f) continue
                    pixels[y * width + x] = colorAt(source, width, height, inside(x + 0.5f, at[0], width.toFloat()), inside(y + 0.5f, at[1], height.toFloat()))
                }
            }
        }
    }

    // The picture between its pixels. See-through ones (a cut-out) count for as much as they cover, so an edge gets no dark rim.
    private fun colorAt(source: IntArray, width: Int, height: Int, x: Float, y: Float): Int {
        val fx = (x - 0.5f).coerceIn(0f, width - 1f)
        val fy = (y - 0.5f).coerceIn(0f, height - 1f)
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val tx = fx - x0
        val ty = fy - y0
        val x1 = min(x0 + 1, width - 1)
        val y1 = min(y0 + 1, height - 1)
        var alpha = 0f
        var red = 0f
        var green = 0f
        var blue = 0f
        fun add(color: Int, share: Float) {
            val cover = (color ushr 24) * share
            alpha += cover
            red += ((color shr 16) and 0xFF) * cover
            green += ((color shr 8) and 0xFF) * cover
            blue += (color and 0xFF) * cover
        }
        add(source[y0 * width + x0], (1f - tx) * (1f - ty))
        add(source[y0 * width + x1], tx * (1f - ty))
        add(source[y1 * width + x0], (1f - tx) * ty)
        add(source[y1 * width + x1], tx * ty)
        if (alpha < 0.5f) return 0
        fun part(sum: Float) = (sum / alpha + 0.5f).toInt().coerceAtMost(0xFF)
        return ((alpha + 0.5f).toInt() shl 24) or (part(red) shl 16) or (part(green) shl 8) or part(blue)
    }
}

/** A point of the picture being drawn, or a step on it, in its pixels. */
internal class Place(val x: Float, val y: Float) {
    operator fun plus(by: Place) = Place(x + by.x, y + by.y)
}

/** A [FaceShape] in pixels of the picture being drawn, and the face's own directions: across it and down it, however the head is held. */
internal class FaceLines(shape: FaceShape, edit: ImageEdit, width: Int, height: Int) {
    private val shown = { points: List<Float> -> edit.toShown(points, width, height) }
    val outline = shown(shape.outline)
    val eyeLines = shape.eyes.map(shown)
    val browLines = shape.brows.map(shown)
    val lipLine = shown(shape.lips)
    val mouthLine = shown(shape.mouth)
    private val noseLine = shown(shape.nose)

    /** A line of a face with room in it, or a draft written by hand has too few points to say where anything is. */
    val isUsable = outline.size >= 6 && eyeLines.size == 2 && eyeLines.all { it.size >= 6 } && lipLine.size >= 6 && noseLine.size >= 4

    val acrossX: Float
    val acrossY: Float

    // Across, a quarter turned towards the mouth; in a mirrored picture that is the other way round.
    val downX: Float
    val downY: Float
    val halfWidth: Float
    val halfHeight: Float
    private val middle: Place

    init {
        var down = Place(0f, 1f)
        if (isUsable) {
            val left = middleOf(eyeLines[0])
            val right = middleOf(eyeLines[1])
            val mouth = middleOf(lipLine)
            val fromEyes = unit(mouth.x - (left.x + right.x) / 2, mouth.y - (left.y + right.y) / 2)
            // Square to the line between the eyes, on the mouth's side; a head turned to the side makes one line short and the other lean, so both count.
            val square = unit(left.y - right.y, right.x - left.x).let { if (it.x * fromEyes.x + it.y * fromEyes.y < 0f) Place(-it.x, -it.y) else it }
            down = unit(fromEyes.x + square.x, fromEyes.y + square.y)
        }
        downX = down.x
        downY = down.y
        acrossX = down.y
        acrossY = -down.x
        val across = extentOf(outline, acrossX, acrossY)
        val along = extentOf(outline, downX, downY)
        halfWidth = max((across.second - across.first) / 2, 1f)
        halfHeight = max((along.second - along.first) / 2, 1f)
        val a = (across.first + across.second) / 2
        val d = (along.first + along.second) / 2
        middle = Place(a * acrossX + d * downX, a * acrossY + d * downY)
    }

    /** A step of [across] and [down] pixels in the face's own directions. */
    fun along(across: Float, down: Float) = Place(across * acrossX + down * downX, across * acrossY + down * downY)

    /** The point [across] and [down] pixels from the middle of the face. */
    fun at(across: Float, down: Float): Place = middle + along(across, down)

    class Part(val middle: Place, val halfWidth: Float)

    val eyes: List<Part> by lazy { eyeLines.map(::partOf) }
    val lips: Part by lazy { partOf(lipLine) }

    /** Around the nostrils and the tip. */
    val nose: Part by lazy { partOf(noseLine) }

    private fun partOf(line: FloatArray): Part {
        val across = extentOf(line, acrossX, acrossY)
        return Part(middleOf(line), max((across.second - across.first) / 2, 1f))
    }

    private companion object {
        fun unit(x: Float, y: Float): Place = hypot(x, y).let { if (it < 1e-3f) Place(0f, 1f) else Place(x / it, y / it) }

        fun middleOf(line: FloatArray): Place {
            var x = 0f
            var y = 0f
            for (at in line.indices step 2) {
                x += line[at]
                y += line[at + 1]
            }
            return Place(x * 2 / line.size, y * 2 / line.size)
        }

        fun extentOf(line: FloatArray, x: Float, y: Float): Pair<Float, Float> {
            var least = Float.MAX_VALUE
            var most = -Float.MAX_VALUE
            for (at in line.indices step 2) {
                val along = line[at] * x + line[at + 1] * y
                least = min(least, along)
                most = max(most, along)
            }
            return least to most
        }
    }
}
