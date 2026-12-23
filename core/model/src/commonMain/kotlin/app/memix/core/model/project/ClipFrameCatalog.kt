package app.memix.core.model.project

import kotlin.math.abs

/**
 * The fixed rules of a clip's framing (P4-16; spec docs/ux/specs/P4-16-clip-crop-rotate-flip-fit.md → How it draws, design/tokens.json →
 * clipFrame). Never read through MemixTheme. Part of every saved draft's look: changing a number after Phase 4 ships changes old drafts.
 *
 * The pipeline, the same in the preview and the export: 1. quarter turns, 2. mirrors, 3. crop, 4. Fit or Fill to the canvas (a main clip only),
 * 5. framing: [MediaClip.transform] (scale and turn about the clip's own center, then position), 6. opacity (overlays).
 */
object ClipFrameCatalog {
    /** A main clip's framing scale runs as an overlay's does: 10% to 500% of its Fit or Fill size. */
    val SCALE_RANGE: ClosedFloatingPointRange<Float> = OverlayCatalog.SCALE_RANGE

    /** The Position panel's Size steps for a main clip: the overlays' ladder, 100% being the clip's own Fit or Fill size. */
    val SIZE_STEPS: List<Float> = OverlayCatalog.SIZE_STEPS

    /** The smallest a main clip is shrunk to by a ratio change, as an overlay's. */
    const val RATIO_CHANGE_SHRINK_FLOOR = OverlayCatalog.RATIO_CHANGE_SHRINK_FLOOR

    /** A transform that moves nothing: what Fit, Fill and Reset put back. */
    val STANDARD = Transform()

    /** True when [transform] is the standard place (within a thousandth), so the clip is exactly as Fit or Fill draw it. */
    fun isStandard(transform: Transform): Boolean =
        abs(transform.centerX - STANDARD.centerX) < EPSILON && abs(transform.centerY - STANDARD.centerY) < EPSILON &&
            abs(transform.scale - STANDARD.scale) < EPSILON && abs(transform.rotationDegrees - STANDARD.rotationDegrees) < EPSILON

    private const val EPSILON = 1e-3f
}

/**
 * True when a main clip is drawn off its standard place: its fixed [MediaClip.transform] isn't standard, or it has keyframes whose look moves, sizes or
 * turns it (keys that only carry its volume don't count). Such a clip is drawn over the whole-frame background instead of between Fit's bars.
 */
val MediaClip.isFramed: Boolean
    get() = if (keyframes.isEmpty()) !ClipFrameCatalog.isStandard(transform) else hasFramingKeyframes

/** True when the clip's keyframes move, size or turn it: Fit or Fill would then rewrite every keyframe's look, so it explains instead (spec P4-02b → Fit or Fill). */
val MediaClip.hasFramingKeyframes: Boolean
    get() = keyframes.any { !ClipFrameCatalog.isStandard(it.look.transform) }

/** True when the clip's shown shape matches the canvas's within [CanvasCatalog.SAME_SHAPE_TOLERANCE], so Fit and Fill draw the same picture. */
fun MediaClip.hasShapeOf(canvas: PixelSize): Boolean = shownSize?.let { hasSameShape(it, canvas) } == true
