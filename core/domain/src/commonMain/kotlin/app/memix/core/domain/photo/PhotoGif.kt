package app.memix.core.domain.photo

import app.memix.core.domain.project.layers
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.PhotoExportFormat
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.core.model.project.StickerLayer
import app.memix.core.model.project.stickerSizeAtScaleOne
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/*
 * The photo editor's animated stickers and the GIF they export as (spec docs/ux/specs/P4-12-stickers-in-video.md → Photo editor changes). Pure functions of the
 * draft, so the sheet, the export and the editor's canvas agree on which layers move and how long the GIF is.
 */

/** The visible sticker layers whose picture is an animation (more than one frame). Hidden layers don't count: they aren't drawn. */
fun Project.animatedStickerLayers(): List<StickerLayer> =
    layers().filterNot { it.hidden }.filterIsInstance<StickerLayer>().filter { it.isAnimated() }

/** Whether the canvas holds something that moves: the GIF segment and the Pause / Play control show only then. */
fun Project.hasAnimatedLayer(): Boolean = animatedStickerLayers().isNotEmpty()

/** Whether the edit from [before] to [after] takes the canvas from at most four moving stickers to more: Show and Duplicate included (spec P4-12 → Limits). Hidden ones don't count. */
fun movesTooManyStickers(before: Project, after: Project): Boolean =
    after.animatedStickerLayers().size > StickerAnimationCatalog.MAX_MOVING_AT_ONCE && before.animatedStickerLayers().size <= StickerAnimationCatalog.MAX_MOVING_AT_ONCE

private fun StickerLayer.isAnimated(): Boolean = (source.animation?.frameCount ?: 0) > 1

/** How a GIF of a draft is cut: [frameCount] frames [StickerAnimationCatalog.GIF_FPS] apart, [lengthUs] long, [cut] when the longest loop was over the cap. */
data class GifPlan(val frameCount: Int, val lengthUs: Long, val cut: Boolean, val movingShare: Float)

/**
 * The GIF this draft would make: as long as its longest animated layer's loop, at most [StickerAnimationCatalog.GIF_MAX_LENGTH_US] (shorter loops repeat inside it, and a seam
 * at the end is accepted). Null when nothing is animated. [GifPlan.movingShare] is the part of the canvas the moving stickers cover (0 to 1), which the size guess needs.
 */
fun Project.gifPlan(): GifPlan? {
    val moving = animatedStickerLayers()
    if (moving.isEmpty()) return null
    val longestLoopUs = moving.maxOf { it.source.animation?.loopDurationUs ?: 0L }
    val frameCount = StickerAnimationCatalog.gifFrameCount(longestLoopUs)
    val canvasSize = PixelSize(canvas.widthPx, canvas.heightPx)
    val covered = moving.sumOf { it.boundingAreaOn(canvasSize).toDouble() }
    val share = (covered / (canvasSize.widthPx.toDouble() * canvasSize.heightPx)).coerceIn(0.0, 1.0)
    return GifPlan(
        frameCount = frameCount,
        lengthUs = StickerAnimationCatalog.gifFrameTimeUs(frameCount),
        cut = longestLoopUs > StickerAnimationCatalog.GIF_MAX_LENGTH_US,
        movingShare = share.toFloat(),
    )
}

// The area of the box a layer's turned picture fits in, in canvas pixels.
private fun StickerLayer.boundingAreaOn(canvasSize: PixelSize): Float {
    val box = stickerSizeAtScaleOne(source.pixelSize, canvasSize)
    val width = box.width * transform.scale
    val height = box.height * transform.scale
    val radians = transform.rotationDegrees * (kotlin.math.PI.toFloat() / 180f)
    val turnedWidth = abs(width * cos(radians)) + abs(height * sin(radians))
    val turnedHeight = abs(width * sin(radians)) + abs(height * cos(radians))
    return turnedWidth * turnedHeight
}

/**
 * About how big the GIF is: the megapixels it actually codes (the first frame whole, then the part the moving stickers cover in each later one) times a rate, or, once this
 * phone has made a GIF, times that measured rate ([measuredMbPerCodedMegapixel]). "About", as for JPG and PNG.
 */
fun estimateGifBytes(plan: GifPlan, output: PixelSize, measuredMbPerCodedMegapixel: Double?): Long {
    val codedMegapixels = codedMegapixels(plan, output)
    val rate = measuredMbPerCodedMegapixel ?: PhotoExportCatalog.estimateMbPerMegapixel(PhotoExportFormat.GIF, quality = 0)
    return (codedMegapixels * rate * BYTES_PER_MB).roundToLong()
}

/** This GIF's rate to learn from: megabytes per coded megapixel. Null when nothing was coded. */
fun measuredGifMbPerCodedMegapixel(sizeBytes: Long, plan: GifPlan, output: PixelSize): Double? {
    val coded = codedMegapixels(plan, output)
    if (coded <= 0.0) return null
    return sizeBytes / BYTES_PER_MB / coded
}

private fun codedMegapixels(plan: GifPlan, output: PixelSize): Double {
    val megapixels = output.widthPx.toDouble() * output.heightPx / PIXELS_PER_MEGAPIXEL
    return megapixels * (1.0 + (plan.frameCount - 1) * plan.movingShare)
}

private const val BYTES_PER_MB = 1_000_000.0
private const val PIXELS_PER_MEGAPIXEL = 1_000_000.0
