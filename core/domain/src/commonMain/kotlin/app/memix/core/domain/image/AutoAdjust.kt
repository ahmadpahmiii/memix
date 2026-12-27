package app.memix.core.domain.image

import app.memix.core.model.project.AdjustPart
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.valueOf
import app.memix.core.model.project.with
import kotlin.math.max
import kotlin.math.min

/**
 * Auto (L-19): the tone and color tools set for one picture, given as 0xAARRGGBB [pixels] without any color edit (a small copy is enough). It
 * stretches a flat picture to nearly black and nearly white, lifts dark shadows or calms bright parts, wakes up dull colors and takes out a
 * slight color cast that shows in the near-grays. Everything else in [current] stays. A picture that needs nothing gets zeros.
 */
fun autoAdjust(pixels: IntArray, current: ImageAdjust): ImageAdjust {
    val brightness = IntArray(LEVELS)
    var colorfulness = 0f
    var grays = 0
    var redMinusBlue = 0f
    var greenMinusOthers = 0f
    var count = 0
    for (pixel in pixels) {
        // What a cut-out left clear isn't part of the picture.
        if (pixel ushr 24 < HALF_CLEAR) continue
        count++
        val r = (pixel shr 16 and 0xFF) / MAX
        val g = (pixel shr 8 and 0xFF) / MAX
        val b = (pixel and 0xFF) / MAX
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        brightness[(luma * (LEVELS - 1)).toInt()]++
        val chroma = max(r, max(g, b)) - min(r, min(g, b))
        colorfulness += chroma
        if (chroma < NEAR_GRAY && luma in 0.2f..0.9f) {
            grays++
            redMinusBlue += r - b
            greenMinusOthers += g - (r + b) / 2f
        }
    }
    if (count == 0) return current
    val darkest = levelAt(brightness, count, 0.01f)
    val middle = levelAt(brightness, count, 0.5f)
    val brightest = levelAt(brightness, count, 0.99f)
    // Without enough near-grays a cast can't be told from the picture's own color (a sunset, a red wall).
    val hasGrays = grays > count * ENOUGH_GRAYS
    return current.copy(
        warmth = if (hasGrays) (-redMinusBlue / grays * CAST).coerceIn(-MAX_CAST, MAX_CAST) else 0f,
        grade = current.grade.copy(
            whites = ((0.96f - brightest) * 3f).coerceIn(0f, 0.8f),
            blacks = ((0.04f - darkest) * 3f).coerceIn(-0.8f, 0f),
            shadows = ((0.42f - middle) * 1.8f).coerceIn(0f, 0.6f),
            highlights = ((0.62f - middle) * 1.5f).coerceIn(-0.4f, 0f),
            vibrance = ((0.3f - colorfulness / count) * 1.5f).coerceIn(0f, 0.35f),
            tint = if (hasGrays) (greenMinusOthers / grays * CAST).coerceIn(-MAX_CAST, MAX_CAST) else 0f,
        ),
    )
}

/** [this] with the tools [autoAdjust] sets taken from [auto], and the rest as it was: the same Auto on clips whose other colors differ. */
fun ImageAdjust.withAuto(auto: ImageAdjust): ImageAdjust = AUTO_PARTS.fold(this) { adjust, part -> adjust.with(part, auto.valueOf(part)) }

private fun levelAt(brightness: IntArray, count: Int, share: Float): Float {
    var seen = 0
    for (level in brightness.indices) {
        seen += brightness[level]
        if (seen > count * share) return level / (LEVELS - 1f)
    }
    return 1f
}

private val AUTO_PARTS = listOf(AdjustPart.HIGHLIGHTS, AdjustPart.SHADOWS, AdjustPart.WHITES, AdjustPart.BLACKS, AdjustPart.VIBRANCE, AdjustPart.WARMTH, AdjustPart.TINT)
private const val HALF_CLEAR = 128
private const val LEVELS = 256
private const val MAX = 255f
private const val NEAR_GRAY = 0.2f
private const val ENOUGH_GRAYS = 0.05f
private const val CAST = 3f
private const val MAX_CAST = 0.3f
