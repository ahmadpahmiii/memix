package app.memix.engine.video.compositor

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A 2D affine map in the row-vector convention of `CGAffineTransform`: x' = a x + c y + tx, y' = b x + d y + ty. All the compositor's geometry is worked out in
 * pixels with the origin at the top-left and y down (the way the project, the editor and `FramingMatrix` think), and flipped to Core Image's bottom-left
 * origin once, at the end ([flipped]). Plain doubles and no Apple types, so the maths reads (and can be checked) on its own.
 */
internal class Affine(val a: Double, val b: Double, val c: Double, val d: Double, val tx: Double, val ty: Double) {
    /** This map first, then [next]. Same order as `CGAffineTransformConcat(this, next)`. */
    infix fun then(next: Affine): Affine = Affine(
        a = a * next.a + b * next.c,
        b = a * next.b + b * next.d,
        c = c * next.a + d * next.c,
        d = c * next.b + d * next.d,
        tx = tx * next.a + ty * next.c + next.tx,
        ty = tx * next.b + ty * next.d + next.ty,
    )

    fun mapX(x: Double, y: Double): Double = a * x + c * y + tx
    fun mapY(x: Double, y: Double): Double = b * x + d * y + ty

    /** This map for pictures whose origin is the bottom-left (Core Image) instead of the top-left: source height [sourceHeight], target height [targetHeight]. */
    fun flipped(sourceHeight: Double, targetHeight: Double): Affine = flipY(sourceHeight) then this then flipY(targetHeight)

    /** The size of the box the map makes of a [width] x [height] picture's corners, and where that box starts. */
    fun boundsOf(width: Double, height: Double): Bounds {
        val xs = doubleArrayOf(mapX(0.0, 0.0), mapX(width, 0.0), mapX(0.0, height), mapX(width, height))
        val ys = doubleArrayOf(mapY(0.0, 0.0), mapY(width, 0.0), mapY(0.0, height), mapY(width, height))
        return Bounds(xs.min(), ys.min(), xs.max(), ys.max())
    }

    class Bounds(val left: Double, val top: Double, val right: Double, val bottom: Double) {
        val width: Double get() = right - left
        val height: Double get() = bottom - top
    }

    companion object {
        val IDENTITY = Affine(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

        fun scale(sx: Double, sy: Double) = Affine(sx, 0.0, 0.0, sy, 0.0, 0.0)
        fun translate(tx: Double, ty: Double) = Affine(1.0, 0.0, 0.0, 1.0, tx, ty)

        /** A turn about the origin that looks clockwise on screen (y is down). */
        fun rotateClockwise(degrees: Double): Affine {
            val radians = degrees * kotlin.math.PI / HALF_TURN_DEGREES
            val cosine = cos(radians)
            val sine = sin(radians)
            return Affine(cosine, sine, -sine, cosine, 0.0, 0.0)
        }

        fun flipY(height: Double) = Affine(1.0, 0.0, 0.0, -1.0, 0.0, height)

        private const val HALF_TURN_DEGREES = 180.0
    }
}

/** A rectangle, top-left origin. */
internal class PixelRect(val x: Double, val y: Double, val width: Double, val height: Double) {
    /** The part of this rectangle that is also in [other]; empty (size 0) when they don't meet. */
    fun intersect(other: PixelRect): PixelRect {
        val left = max(x, other.x)
        val top = max(y, other.y)
        val right = min(x + width, other.x + other.width)
        val bottom = min(y + height, other.y + other.height)
        return PixelRect(left, top, max(0.0, right - left), max(0.0, bottom - top))
    }
}
