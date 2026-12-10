package app.memix.core.model.project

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

    /**
     * The mask value (0 to 1) where the cut edge sits, for an Edge size of [steps] (negative shrinks, positive grows). P4-13a draws the edge in mask values on the
     * model's 256-pixel answer: one step moves the threshold by [EDGE_THRESHOLD_STEP]. P4-13b replaces this with the spec's distance ramp at the output size.
     */
    fun thresholdOf(steps: Int): Float = 0.5f - steps.coerceIn(-EDGE_STEP_RANGE, EDGE_STEP_RANGE) * EDGE_THRESHOLD_STEP

    /** Half the width, in mask values, of the soft edge for [softness] 0 to 1: a narrow hard edge at 0, a wide feather at 1. */
    fun halfRampOf(softness: Float): Float = HALF_RAMP_MIN + (HALF_RAMP_MAX - HALF_RAMP_MIN) * softness.coerceIn(0f, 1f)

    private const val EDGE_THRESHOLD_STEP = 0.04f
    private const val HALF_RAMP_MIN = 0.02f
    private const val HALF_RAMP_MAX = 0.25f

    /** [VideoCutOut] held to its ranges. */
    fun clean(cutOut: VideoCutOut): VideoCutOut = cutOut.copy(
        softness = cutOut.softness.coerceIn(0f, 1f),
        edgeSize = cutOut.edgeSize.coerceIn(-EDGE_STEP_RANGE, EDGE_STEP_RANGE),
        steady = cutOut.steady.coerceIn(0f, 1f),
    )
}
