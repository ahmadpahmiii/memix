package app.memix.core.model.project

import kotlin.math.roundToInt

/**
 * The fixed rules of video background removal (P4-13; spec → How it is cut, design/tokens.json → cutoutVideo). Content values, never read
 * through MemixTheme. Part of every saved draft's look: changing a number after the closed test needs a schema bump (CLAUDE.md rule 6).
 */
object CutOutVideoCatalog {
    /** Analytics id of the tool (`tool_use`). */
    const val ID = "remove_bg"

    /** The longest source range that is cut, in whole seconds, and the most frames a second that are cut (a 60 fps clip gets a cut for every second frame). */
    const val MAX_SOURCE_SECONDS = 60
    const val MAX_SOURCE_US = MAX_SOURCE_SECONDS * 1_000_000L
    const val FRAME_RATE = 30

    /** One frame of the cut's grid, rounded down to whole µs: only for lengths (the gap rule); frame positions use [indexAt] and [timeOf], which are exact. */
    const val FRAME_INTERVAL_US = 1_000_000L / FRAME_RATE

    /** The model the masks come from (the MediaPipe selfie segmenter, 256 x 256 float16, Apache-2.0). Bump when the model file changes. */
    const val MODEL_VERSION = 1

    /** The longest side, in pixels, of a cached mask: the model's own input size. */
    const val MASK_LONG_SIDE_PX = 256

    /** A gap of frames with no person shorter than this holds the last cut; a longer one removes everything. */
    const val GAP_HOLD_US = 300_000L

    /** Fewer than this share of the cut frames with a person is "nothing found". */
    const val NOTHING_FOUND_SHARE = 0.10f

    /** The share of a mask's pixels (above half confidence) that counts a frame as holding a person. */
    const val PERSON_FRAME_SHARE = 0.005f

    /** The Checkerboard view's two grays (the canvas `#111111` and surface-raised `#2C2C2C` of the design tokens) and how many cells span the frame's shorter side (12 dp cells on a 360 dp stage). */
    const val CHECKER_DARK_ARGB = 0xFF111111.toInt()
    const val CHECKER_LIGHT_ARGB = 0xFF2C2C2C.toInt()
    const val CHECKER_CELLS_ACROSS = 30

    const val DEFAULT_SOFTNESS = 0.3f
    const val DEFAULT_STEADY = 0.5f
    const val EDGE_STEP_RANGE = 5

    /** The edge ramp, as a share of the shorter side: 0.2% at softness 0 to 1.5% at 100%. */
    const val RAMP_MIN_SHARE = 0.002f
    const val RAMP_MAX_SHARE = 0.015f

    /** One Edge size step, as a share of the shorter side. */
    const val EDGE_STEP_SHARE = 0.002f

    /** The stage banner and the chip show the percent once the work has taken this long. */
    const val STATUS_AFTER_MS = 1_000L

    /** The cache the masks live in is cut back to this many bytes (least recently used clips first) when a job starts. */
    const val CACHE_MAX_BYTES = 200L * 1024 * 1024

    /** The index of the mask frame that covers source time [sourceUs]. */
    fun indexAt(sourceUs: Long): Int = (sourceUs.coerceAtLeast(0) * FRAME_RATE / MICROS_PER_SECOND).toInt()

    /** The first source time of mask frame [index]. */
    fun timeOf(index: Int): Long = index * MICROS_PER_SECOND / FRAME_RATE

    private const val MICROS_PER_SECOND = 1_000_000L

    /** The alpha ramp across the edge, as a share of the shorter side, for [softness] 0 to 1. */
    fun rampOf(softness: Float): Float = RAMP_MIN_SHARE + (RAMP_MAX_SHARE - RAMP_MIN_SHARE) * softness.coerceIn(0f, 1f)

    /** Half the width of the alpha ramp across the edge, as a share of the shorter side, for [softness] 0 to 1. */
    fun halfRampShareOf(softness: Float): Float = rampOf(softness) / 2

    /** How far the edge moves for an Edge size of [steps] (negative shrinks, positive grows), as a share of the shorter side. */
    fun edgeShiftShareOf(steps: Int): Float = steps.coerceIn(-EDGE_STEP_RANGE, EDGE_STEP_RANGE) * EDGE_STEP_SHARE

    /** How many neighboring frames each side the cut is averaged over for [steady] 0 to 1: 0 to [MAX_STEADY_FRAMES] (spec → How it is cut). */
    fun steadyRadiusOf(steady: Float): Int = (steady.coerceIn(0f, 1f) * MAX_STEADY_FRAMES).roundToInt()

    /** The most neighboring frames, each side, that Steady edges averages. */
    const val MAX_STEADY_FRAMES = 4

    /** The distance field the refine reads (P4-13b) is kept for this many mask texels each side of the edge; farther is "inside" or "outside". */
    const val FIELD_RANGE_TEXELS = 6f

    /** The same with a body effect (L-54), whose light reaches farther out. */
    const val FIELD_FAR_TEXELS = 36f

    /**
     * The export's guided step (spec → Export: the cut is upsampled with an edge-aware filter against the full-resolution frame) may move the edge by at most this
     * share of the shorter side, which is inside the 6 px band (at 1080) where the export is allowed to differ from the preview.
     */
    const val GUIDE_SHIFT_SHARE = 0.003f

    /** The band, as a share of the shorter side (6 px at 1080), outside which the export must match the preview (spec → How it is cut: What matches). */
    const val MATCH_BAND_SHARE = 6f / 1080f

    /**
     * How far the export's guided step may move the edge for [softness]: [GUIDE_SHIFT_SHARE], less as the ramp widens so that half the ramp plus the shift stays inside
     * [MATCH_BAND_SHARE] (nothing from about 70% softness up, where the preview's own ramp already fills the band). The ramp, not the shift, is what reaches pixels outside the band.
     */
    fun guideShiftShareOf(softness: Float): Float = (MATCH_BAND_SHARE - halfRampShareOf(softness)).coerceIn(0f, GUIDE_SHIFT_SHARE)

    /** The guide's trust ramps (the spread of the two sides' colors, squared) and its reach from the edge, in mask texels: the shader and [CutOutField.guidedShiftShare] read these. The guide is off past [GUIDE_BAND_TO_TEXELS], so an Edge size of 4 or more (0.8% of the shorter side, over one mask texel on a 16:9 clip) leaves the band the guide works in. */
    const val GUIDE_SPAN_FROM = 0.02f
    const val GUIDE_SPAN_TO = 0.08f
    const val GUIDE_BAND_FROM_TEXELS = 1.0f
    const val GUIDE_BAND_TO_TEXELS = 1.5f

    /** The guided step looks for the picture's inside and outside colors this many mask texels each side of the edge. */
    const val GUIDE_REACH_TEXELS = 1.5f

    /** The brush's cap on points over a whole clip (spec → How it is cut: Limits). */
    const val MAX_STROKE_POINTS = 2_000

    /** [VideoCutOut] held to its ranges. */
    fun clean(cutOut: VideoCutOut): VideoCutOut = cutOut.copy(
        softness = cutOut.softness.coerceIn(0f, 1f),
        edgeSize = cutOut.edgeSize.coerceIn(-EDGE_STEP_RANGE, EDGE_STEP_RANGE),
        steady = cutOut.steady.coerceIn(0f, 1f),
        body = cutOut.body?.let { it.copy(strength = it.strength.coerceIn(0f, 1f)) },
    )
}
