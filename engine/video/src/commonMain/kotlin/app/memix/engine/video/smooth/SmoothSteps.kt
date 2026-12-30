package app.memix.engine.video.smooth

import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

/**
 * Hands out the pictures of a smooth copy (L-59) while the file's pictures come in one by one: at each of [timesUs] (ascending, on the same clock as the file's pictures) either one of the
 * file's or one between the two around it. After every [onPicture], and after the last one, [take] is called until it gives null.
 */
internal class SmoothSteps(private val timesUs: LongArray) {
    private var next = 0
    private var beforeUs = NONE
    private var afterUs = NONE

    /** The copy's picture number [index]: [share] of the way from the file's last but one picture (0) to its last (1). */
    class Step(val index: Int, val share: Float) {
        /** Whether it is neither of the two, so it has to be drawn from both. */
        val isInBetween: Boolean get() = share > 0f && share < 1f
    }

    fun onPicture(timeUs: Long) {
        beforeUs = afterUs
        afterUs = timeUs
    }

    /** The next picture that needs nothing later than the file's last one; with [isLast] the file has no more, and its last picture stands for the rest. */
    fun take(isLast: Boolean): Step? {
        val timeUs = timesUs.getOrNull(next)?.takeIf { afterUs != NONE && (it < afterUs || isLast) } ?: return null
        val index = next++
        if (beforeUs == NONE || afterUs <= beforeUs) return Step(index, 1f)
        val share = (timeUs - beforeUs).toFloat() / (afterUs - beforeUs)
        return Step(index, if (share < SAME_PICTURE) 0f else if (share > 1f - SAME_PICTURE) 1f else share)
    }

    private companion object {
        const val NONE = Long.MIN_VALUE

        /** This close to a picture of the file, that picture is shown as it is. */
        const val SAME_PICTURE = 0.03f
    }
}

/** How the parts of the file's last two pictures moved (L-59), found on a small gray version of them ([width] x [height]), and whether they belong together at all. */
internal class PictureMoves(val width: Int, val height: Int) {
    private val finder = FlowFinder(width, height)
    private var before: FlowFinder.Levels? = null
    private var after: FlowFinder.Levels? = null

    /** The file's next picture came in. */
    fun onPicture() {
        before = after
        after = null
    }

    /**
     * For each pixel of the small picture four shares of its width and height: where what the earlier picture shows there is in the later one, as a step, and where what the later one shows
     * there was in the earlier. Null when the two are different scenes: nothing between them makes sense. [grayBefore] and [grayAfter] give the small pictures (0 to 255), when they are needed.
     */
    fun find(grayBefore: () -> FloatArray, grayAfter: () -> FloatArray): FloatArray? {
        val a = before ?: finder.levelsOf(grayBefore()).also { before = it }
        val b = after ?: finder.levelsOf(grayAfter()).also { after = it }
        val (there, back) = runBlocking {
            val back = async(Dispatchers.Default) { finder.flow(b, a) }
            finder.flow(a, b) to back.await()
        }
        if (!isOneScene(there, back)) return null
        return FloatArray(4 * width * height) { i ->
            val pixel = i / 4 * 2
            when (i % 4) {
                0 -> there[pixel] / width
                1 -> there[pixel + 1] / height
                2 -> back[pixel] / width
                else -> back[pixel + 1] / height
            }
        }
    }

    // Going there and back ends where it began for nearly every pixel of a moving picture (over 0.8 of them in tests), and for next to none across a cut (under 0.15).
    private fun isOneScene(there: FloatArray, back: FloatArray): Boolean {
        var agreeing = 0
        for (y in 0 until height) for (x in 0 until width) {
            val i = 2 * (y * width + x)
            val dx = there[i]
            val dy = there[i + 1]
            val at = 2 * ((y + dy + 0.5f).toInt().coerceIn(0, height - 1) * width + (x + dx + 0.5f).toInt().coerceIn(0, width - 1))
            val offX = dx + back[at]
            val offY = dy + back[at + 1]
            if (sqrt(offX * offX + offY * offY) < SmoothShading.NEAR_PX + SmoothShading.NEAR_SHARE * sqrt(dx * dx + dy * dy)) agreeing++
        }
        return agreeing > ONE_SCENE_SHARE * width * height
    }

    private companion object {
        const val ONE_SCENE_SHARE = 0.3f
    }
}

/** The numbers the two phones' in-between drawing shares (the Android shader `SmoothShaders`, the iPhone kernel `smooth_between.cikernel`). */
internal object SmoothShading {
    /** The longer side of the small pictures the movement is found on. */
    const val LONG_SIDE_PX = 160

    /** How far from where it began a there-and-back trip may end and still be trusted: this many small pixels, and this share of the step. */
    const val NEAR_PX = 0.5f
    const val NEAR_SHARE = 0.1f

    /** The small picture's size for a picture of [widthPx] x [heightPx]. */
    fun smallSizeOf(widthPx: Int, heightPx: Int): Pair<Int, Int> {
        val scale = LONG_SIDE_PX.toFloat() / maxOf(widthPx, heightPx)
        return maxOf(LEAST_SIDE_PX, (widthPx * scale + 0.5f).toInt()) to maxOf(LEAST_SIDE_PX, (heightPx * scale + 0.5f).toInt())
    }

    private const val LEAST_SIDE_PX = 16
}
