package app.memix.core.domain.text

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * One user-perceived character of a caption laid out straight, in the words' own pixels (origin at their top-left): the characters [start] until [end] on [line],
 * and its box. [index] is its place in the reading order, for a reveal (Typewriter, Erase).
 */
class LaidCluster(val index: Int, val line: Int, val start: Int, val end: Int, val leftPx: Float, val topPx: Float, val rightPx: Float, val bottomPx: Float)

/** Where a cluster goes on the circle: moved sideways by [shiftPx] to the middle of the words, then turned [degrees] clockwise about the circle's center. */
class BentCluster(val cluster: LaidCluster, val shiftPx: Float, val degrees: Float)

/** Words bent along a circle around ([centerXPx], [centerYPx]), and the box they fill, all in the pixels of the straight words. */
class BentWords(val clusters: List<BentCluster>, val centerXPx: Float, val centerYPx: Float, val leftPx: Float, val topPx: Float, val rightPx: Float, val bottomPx: Float)

/**
 * Words bent along a circle (L-44), the same on both phones: the caption is laid out straight, [widthPx] x [heightPx] of [emPx] letters, and each cluster keeps its shape
 * and is only turned, so letters never warp and Devanagari syllables stay whole. [curve] above 0 bends like a rainbow, below 0 like a smile, and 1 or -1 is as
 * tight as these words can go: one long line nearly closes its circle, and a short or tall block stops where its inner line still has room. Every line has its own circle
 * around the same center.
 */
fun bendWords(clusters: List<LaidCluster>, widthPx: Float, heightPx: Float, emPx: Float, curve: Float): BentWords {
    val tightest = max(widthPx / MOST_RADIANS + max(0f, heightPx - LINE_EM * emPx) / 2f, heightPx / 2f + INNER_ROOM_EM * emPx)
    val radius = tightest / abs(curve).coerceIn(MIN_CURVE, 1f)
    val isRainbow = curve > 0f
    val centerX = widthPx / 2f
    val centerY = if (isRainbow) heightPx / 2f + radius else heightPx / 2f - radius
    var left = Float.MAX_VALUE
    var top = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    var bottom = -Float.MAX_VALUE
    val bent = clusters.map { cluster ->
        val shift = centerX - (cluster.leftPx + cluster.rightPx) / 2f
        val along = -shift / abs(centerY - (cluster.topPx + cluster.bottomPx) / 2f)
        val radians = (if (isRainbow) along else -along).toDouble()
        val cosine = cos(radians).toFloat()
        val sine = sin(radians).toFloat()
        for (x in floatArrayOf(cluster.leftPx + shift - centerX, cluster.rightPx + shift - centerX)) {
            for (y in floatArrayOf(cluster.topPx - centerY, cluster.bottomPx - centerY)) {
                left = min(left, centerX + x * cosine - y * sine)
                right = max(right, centerX + x * cosine - y * sine)
                top = min(top, centerY + x * sine + y * cosine)
                bottom = max(bottom, centerY + x * sine + y * cosine)
            }
        }
        BentCluster(cluster, shift, (radians * HALF_TURN / PI).toFloat())
    }
    return if (bent.isEmpty()) BentWords(bent, centerX, centerY, 0f, 0f, widthPx, heightPx) else BentWords(bent, centerX, centerY, left, top, right, bottom)
}

private const val MIN_CURVE = 0.01f

/** About one line of letters, em: a caption of one line has no inner line to leave room for. */
private const val LINE_EM = 1.5f

/** The widest line at the strongest bend: 330 degrees, so its ends never touch. */
private const val MOST_RADIANS = (330.0 * PI / 180.0).toFloat()

/** The innermost line keeps at least this radius beyond its own height, em. */
private const val INNER_ROOM_EM = 0.6f
private const val HALF_TURN = 180.0
