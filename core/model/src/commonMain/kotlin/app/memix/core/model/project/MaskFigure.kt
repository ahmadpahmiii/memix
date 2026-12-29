package app.memix.core.model.project

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A mask shape that is a drawn figure (L-49, spec docs/ux/specs/L-49-more-masks-and-speed.md): a ring of [points] points with a corner between each two, or the
 * heart ([points] 0). The one place its numbers live: the two shaders and `MaskMath` measure the distance to its edge from [normalX], [normalY] and the box
 * below, and the editor draws [outline]. Points are in the figure's own axes, y down, a ring's points at distance 1 from (0, 0).
 */
class MaskFigure private constructor(
    /** How many points the ring has; 0 is the heart. */
    val points: Int,
    /** The way out of the straight edge that leaves a point, in axes turned so the point is at (1, 0) and mirrored so the edge runs to y > 0. */
    val normalX: Float,
    val normalY: Float,
    corners: List<Pair<Double, Double>>,
) {
    /** The box the figure just fits in: a mask's width and height stretch this box. */
    val middleX: Float = ((corners.minOf { it.first } + corners.maxOf { it.first }) / 2).toFloat()
    val middleY: Float = ((corners.minOf { it.second } + corners.maxOf { it.second }) / 2).toFloat()
    val halfWidth: Float = ((corners.maxOf { it.first } - corners.minOf { it.first }) / 2).toFloat()
    val halfHeight: Float = ((corners.maxOf { it.second } - corners.minOf { it.second }) / 2).toFloat()

    /** The figure's outline as x, y pairs in that box, -1 to 1 on both axes: what the editor draws. */
    val outline: FloatArray = FloatArray(corners.size * 2) { index ->
        val (x, y) = corners[index / 2]
        if (index % 2 == 0) (x.toFloat() - middleX) / halfWidth else (y.toFloat() - middleY) / halfHeight
    }

    /** The width and height that show the figure undistorted with its longer side at [longer] (shares of the clip's shorter side). */
    fun widthAt(longer: Float): Float = longer * halfWidth / max(halfWidth, halfHeight)
    fun heightAt(longer: Float): Float = longer * halfHeight / max(halfWidth, halfHeight)

    companion object {
        // A square standing on its tip at (0, 0) with a round cap on each upper side.
        private const val CAP_X = 0.25
        private const val CAP_Y = 0.75
        private const val CAP_STEPS = 24

        /** The radius of the heart's two caps: half the square's side. */
        const val HEART_CAP_RADIUS = 0.35355339f

        val HEART = MaskFigure(points = 0, normalX = 0f, normalY = 0f, corners = heartCorners())
        val STAR = ring(points = 5, inner = 0.42)
        val TRIANGLE = polygon(points = 3)
        val DIAMOND = polygon(points = 4)
        val HEXAGON = polygon(points = 6)
        val BURST = ring(points = 14, inner = 0.76)

        // Straight sides from point to point: the corner between two points lies on the line that joins them.
        private fun polygon(points: Int) = ring(points, inner = cos(PI / points))

        private fun ring(points: Int, inner: Double): MaskFigure {
            val half = PI / points
            val edgeX = inner * cos(half) - 1
            val edgeY = inner * sin(half)
            val length = sqrt(edgeX * edgeX + edgeY * edgeY)
            val corners = List(points * 2) { index ->
                val distance = if (index % 2 == 0) 1.0 else inner
                distance * sin(half * index) to -distance * cos(half * index)
            }
            return MaskFigure(points, (edgeY / length).toFloat(), (-edgeX / length).toFloat(), corners)
        }

        private fun heartCorners(): List<Pair<Double, Double>> {
            val right = List(CAP_STEPS + 1) { step ->
                // From the square's right corner over the cap to the notch in the middle.
                val angle = -PI / 4 + PI * step / CAP_STEPS
                CAP_X + HEART_CAP_RADIUS * cos(angle) to -(CAP_Y + HEART_CAP_RADIUS * sin(angle))
            }
            return listOf(0.0 to 0.0) + right + right.dropLast(1).reversed().map { (x, y) -> -x to y }
        }
    }
}

/** The figure this shape draws; null for the four shapes of P4-03b, which are plain formulas. */
val MaskShape.figure: MaskFigure?
    get() = when (this) {
        MaskShape.RECTANGLE, MaskShape.CIRCLE, MaskShape.LINEAR, MaskShape.MIRROR -> null
        MaskShape.HEART -> MaskFigure.HEART
        MaskShape.STAR -> MaskFigure.STAR
        MaskShape.TRIANGLE -> MaskFigure.TRIANGLE
        MaskShape.DIAMOND -> MaskFigure.DIAMOND
        MaskShape.HEXAGON -> MaskFigure.HEXAGON
        MaskShape.BURST -> MaskFigure.BURST
    }

/**
 * The numbers a mask shader needs for [figure] stretched to a half size of [halfX] by [halfY] pixels, written into [scale] (x, y: pixels to the figure's axes;
 * z, w: its middle) and [edge] (x, y: the way out of a straight edge; z: how many points; w: pixels for one of its units). With no figure both hold harmless numbers,
 * because the iOS kernel measures every shape and only then picks one.
 */
fun writeFigure(figure: MaskFigure?, halfX: Float, halfY: Float, scale: FloatArray, edge: FloatArray) {
    if (figure == null) {
        scale.fill(0f)
        edge.fill(0f)
        edge[2] = 1f
        return
    }
    scale[0] = figure.halfWidth / halfX
    scale[1] = figure.halfHeight / halfY
    scale[2] = figure.middleX
    scale[3] = figure.middleY
    edge[0] = figure.normalX
    edge[1] = figure.normalY
    edge[2] = max(figure.points, 1).toFloat()
    edge[3] = min(halfX / figure.halfWidth, halfY / figure.halfHeight)
}
