package app.memix.core.model.project

/**
 * Where a reaction (or your own version of a video) sits next to the video it answers (L-36, spec docs/ux/specs/L-36-react.md). The first four split the canvas in two halves
 * and name the reaction's half; the last two float it, small, over the video. The ids go out as the `value` of `tool_use` `react`: never rename.
 */
enum class ReactLayout(val id: String, val isHalf: Boolean) {
    TOP("top", true),
    BOTTOM("bottom", true),
    LEFT("left", true),
    RIGHT("right", true),
    CORNER("corner", false),
    CIRCLE("circle", false),
}

/** The fixed numbers of [ReactLayout]. A layout is saved as plain places, crops and masks, so changing a number here never changes an old draft. */
object ReactCatalog {
    /** A reaction lands on top, with the video it answers under it; on a wide canvas, where halves on top of each other are thin strips, at the left. */
    fun landingOn(canvas: PixelSize): ReactLayout = if (canvas.widthPx > canvas.heightPx) ReactLayout.LEFT else ReactLayout.TOP

    /** A half is filled by cutting the picture; the cut starts this far down what is left over, because a face sits in the upper part of a selfie. */
    const val CROP_FROM_TOP_SHARE = 0.35f

    /** The small window: its width as a share of the canvas's shorter side, and its shape (width over height). */
    const val CORNER_WIDTH_SHARE = 0.38f
    const val CORNER_ASPECT = 3f / 4f
    const val CORNER_ROUNDNESS = 0.2f

    /** The round window's width as a share of the canvas's shorter side. */
    const val CIRCLE_WIDTH_SHARE = 0.42f

    /** A small window's distance to the canvas's edges, as a share of the shorter side. */
    const val MARGIN_SHARE = 0.04f

    /** On a canvas this narrow (9:16, 4:5) the window stays above the words TikTok, Reels and Shorts write over the bottom of a video. */
    const val TALL_ASPECT = 0.7f
    const val TALL_BOTTOM_SHARE = 0.2f
}
