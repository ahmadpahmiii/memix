package app.memix.core.model.project

/**
 * The rules for stickers in video, the user's own files and animated pictures (P4-12; spec docs/ux/specs/P4-12-stickers-in-video.md → Limits,
 * Landing a sticker). User content, not chrome, so these are not design tokens in Kotlin; `design/tokens.json` → `stickerAnimation` says the same numbers.
 * The size of a sticker on the canvas is the photo editor's rule ([stickerSizeAtScaleOne]).
 */
object StickerAnimationCatalog {
    /** The most a picked file may weigh: it is read into memory and copied twice (the store and the project). */
    const val MAX_FILE_BYTES = 15L * 1024 * 1024

    /** The same limit as a number of megabytes, for the copy ("up to 15 MB"). */
    const val MAX_FILE_MB = 15

    /** The longer side of a picked still picture (PNG, or a one-frame GIF or WebP). */
    const val MAX_LONG_SIDE_PX = 2048

    /**
     * The longer side of an animation (GIF or WebP with several frames): lower than a still's, because the decoder keeps a picture of this size per sticker and up to four
     * play at once (code review of P4-12a). The "too big" toast names this number, which is always safe advice.
     */
    const val MAX_ANIMATED_LONG_SIDE_PX = 1024

    /** The most frames an animation may have. */
    const val MAX_FRAMES = 300

    /** The longest one loop may last, µs. */
    const val MAX_LOOP_US = 30_000_000L

    /** The same limit in seconds, for the copy. */
    const val MAX_LOOP_SECONDS = 30

    /** How many animated stickers may be on the stage at the same moment; a still sticker costs nothing, so there is no limit on those. */
    const val MAX_MOVING_AT_ONCE = 4

    /** A picked file over this size shows the "Adding…" line while it is read. */
    const val ADDING_LINE_OVER_BYTES = 5L * 1024 * 1024

    /** How long a still sticker, or the whole loops nearest to it for an animated one, lands for, µs. */
    const val LANDING_TARGET_US = 3_000_000L

    /** The longest an animated sticker lands for: a loop over this lands as this long. */
    const val LANDING_CAP_US = 10_000_000L

    /** A sticker landing with less than this left in the video is moved back to end at the end of the video. */
    const val MIN_LANDING_US = 1_000_000L

    /** Where a new sticker's center lands, first free slot first (the same slots as an overlay); a slot is taken when a visible sticker's or overlay's center is within [SLOT_TAKEN_WITHIN]. */
    val LANDING_SLOTS: List<Pair<Float, Float>> = OverlayCatalog.LANDING_SLOTS

    /** How near (as a fraction of the canvas) another picture's center must be for a slot to count as taken. */
    const val SLOT_TAKEN_WITHIN = 0.1f

    /** A sticker at 0% would be invisible but still selectable; with keyframes it may fade to nothing ([KeyframeCatalog.OPACITY_RANGE]). */
    val OPACITY_RANGE: ClosedFloatingPointRange<Float> = 0.1f..1f

    /** The photo GIF export's frame rate (spec → Export: GIF). */
    const val GIF_FPS = 20

    /** Every GIF frame's delay in centiseconds: 1 / [GIF_FPS] s, above the 2 cs that browsers clamp. */
    const val GIF_FRAME_DELAY_CS = 5

    /** The canvas's shorter side the GIF offers, in pixels; 1080 would be huge and chat apps refuse it. */
    val GIF_SHORT_SIDES_PX: List<Int> = listOf(480, 720)
    const val GIF_DEFAULT_SHORT_SIDE_PX = 480

    /** The longest a GIF plays before it repeats; a longer loop is cut here. */
    const val GIF_MAX_LENGTH_US = 10_000_000L

    /** A GIF estimated over this many bytes gets the "some chat apps refuse it" notice. */
    const val GIF_BIG_BYTES = 10_000_000L

    private const val GIF_FRAME_US = 1_000_000L / GIF_FPS

    /** How many frames a GIF of a loop [loopUs] long has: the loop in whole frames (at least one), cut at [GIF_MAX_LENGTH_US]. */
    fun gifFrameCount(loopUs: Long): Int = ((minOf(loopUs, GIF_MAX_LENGTH_US) + GIF_FRAME_US / 2) / GIF_FRAME_US).toInt().coerceAtLeast(1)

    /** The time of GIF frame [index], µs from the start: frames are one [GIF_FPS]th apart, so they don't drift. */
    fun gifFrameTimeUs(index: Int): Long = index * GIF_FRAME_US

    /** A frame delay shorter than this is one the file did not mean (GIFs write 0 and 1 centisecond); it counts as [DEFAULT_FRAME_DELAY_US], like browsers show it. */
    const val SHORT_FRAME_DELAY_US = 20_000L

    /** What a frame delay under [SHORT_FRAME_DELAY_US] counts as, µs. */
    const val DEFAULT_FRAME_DELAY_US = 100_000L

    /** The frame delay as the animation plays it: [rawUs] from the file, with the short-delay rule applied. */
    fun playedDelayUs(rawUs: Long): Long = if (rawUs < SHORT_FRAME_DELAY_US) DEFAULT_FRAME_DELAY_US else rawUs

    /**
     * How long a new animated sticker lasts: a whole number of its loops, nearest to [LANDING_TARGET_US] (at least one), at most [LANDING_CAP_US]; a
     * loop over the cap lands as the cap. A still sticker (no [loopUs]) lasts [LANDING_TARGET_US].
     */
    fun landingLengthUs(loopUs: Long?): Long {
        if (loopUs == null || loopUs <= 0) return LANDING_TARGET_US
        if (loopUs >= LANDING_CAP_US) return LANDING_CAP_US
        val loops = ((LANDING_TARGET_US + loopUs / 2) / loopUs).coerceAtLeast(1)
        // Whole loops, but never past the cap: drop to the largest whole number that fits.
        val fitting = minOf(loops, LANDING_CAP_US / loopUs)
        return fitting * loopUs
    }
}

/**
 * Which picture of an animation shows when (spec → Animated stickers play in sync with the timeline). The one answer for the preview, the export and
 * the stage, so they agree to the frame: a pure function of timeline time, never of the wall clock.
 */
class FrameTimeline(delaysUs: List<Long>) {
    /** Where each frame starts inside one loop, µs, with the loop's length last (so it has one more entry than there are frames). */
    private val startsUs: LongArray = LongArray(delaysUs.size + 1).also { starts ->
        var sum = 0L
        delaysUs.forEachIndexed { index, delay ->
            starts[index] = sum
            sum += StickerAnimationCatalog.playedDelayUs(delay)
        }
        starts[delaysUs.size] = sum
    }

    val frameCount: Int get() = startsUs.size - 1

    /** How long one loop lasts, µs: the played delays added up. */
    val loopUs: Long get() = startsUs[frameCount]

    /** The index of the frame that shows [loopPositionUs] into the loop (0 until [loopUs]); a position outside is wrapped. */
    fun frameAtLoopPosition(loopPositionUs: Long): Int {
        if (frameCount <= 1 || loopUs <= 0) return 0
        val position = floorModUs(loopPositionUs, loopUs)
        // Binary search for the last frame that has started.
        var low = 0
        var high = frameCount - 1
        while (low < high) {
            val middle = (low + high + 1) ushr 1
            if (startsUs[middle] <= position) low = middle else high = middle - 1
        }
        return low
    }

    /** The frame a sticker item shows at timeline time [timeUs]: counted from [startUs] and shifted by [trimInUs]. */
    fun frameAt(timeUs: Long, startUs: Long, trimInUs: Long): Int = frameAtLoopPosition(timeUs - startUs + trimInUs)

    /** The measured facts of this animation, for the file's [MediaRef]. */
    fun info(): AnimationInfo = AnimationInfo(frameCount, loopUs)
}

/** The sticker's picture index at timeline time [timeUs] in an animation measured as [info] with the frame table [timeline] (null for a still: always 0). */
fun StickerItem.frameIndexAt(timeUs: Long, timeline: FrameTimeline?): Int = timeline?.frameAt(timeUs, startUs, trimInUs) ?: 0

private fun floorModUs(value: Long, modulus: Long): Long {
    val remainder = value % modulus
    return if (remainder < 0) remainder + modulus else remainder
}
