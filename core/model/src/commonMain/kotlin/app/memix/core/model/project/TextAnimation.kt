package app.memix.core.model.project

import app.memix.core.model.text.graphemeCount
import kotlinx.serialization.Serializable

/**
 * One animation of a caption (P4-11, schema 22): [id] is one of the [TextAnimationCatalog] ids, saved forever; an id this build can't draw is kept and draws
 * nothing. [durationUs] is how long an In or Out animation takes, or one cycle of a Loop. A Typewriter or Erase saved with 0 gets 0.04 s per character when it
 * lands ([TextAnimationCatalog.resolved]).
 */
@Serializable
data class TextAnim(val id: String, val durationUs: Long)

/** The three slots of a caption: one of each at a time (spec docs/ux/specs/P4-11-text-animations-and-looks.md, question 1). */
enum class TextAnimKind { IN, OUT, LOOP }

/**
 * The caption animations' fixed content, shared by both engines (spec P4-11 → Rules behind the layer; design/tokens.json → textAnimation). Every number
 * here is part of every saved draft's look: changing one after the closed test (about 25 Jan 2027) needs a schema bump.
 */
object TextAnimationCatalog {
    // The ids, saved forever; the lists below, the math and the looks all use these.
    const val IN_FADE = "in_fade"
    const val IN_POP = "in_pop"
    const val IN_SLIDE_UP = "in_slide_up"
    const val IN_SLIDE_DOWN = "in_slide_down"
    const val IN_SLIDE_LEFT = "in_slide_left"
    const val IN_SLIDE_RIGHT = "in_slide_right"
    const val IN_DROP = "in_drop"
    const val IN_ZOOM = "in_zoom"
    const val IN_SPIN = "in_spin"
    const val IN_TYPEWRITER = "in_typewriter"
    const val OUT_FADE = "out_fade"
    const val OUT_SHRINK = "out_shrink"
    const val OUT_SLIDE_UP = "out_slide_up"
    const val OUT_SLIDE_DOWN = "out_slide_down"
    const val OUT_SLIDE_LEFT = "out_slide_left"
    const val OUT_SLIDE_RIGHT = "out_slide_right"
    const val OUT_FALL = "out_fall"
    const val OUT_ZOOM = "out_zoom"
    const val OUT_SPIN = "out_spin"
    const val OUT_ERASE = "out_erase"
    const val LOOP_PULSE = "loop_pulse"
    const val LOOP_WOBBLE = "loop_wobble"
    const val LOOP_SHAKE = "loop_shake"
    const val LOOP_BOUNCE = "loop_bounce"
    const val LOOP_FLOAT = "loop_float"
    const val LOOP_BLINK = "loop_blink"
    const val LOOP_SPIN = "loop_spin"

    val inIds: List<String> = listOf(IN_FADE, IN_POP, IN_SLIDE_UP, IN_SLIDE_DOWN, IN_SLIDE_LEFT, IN_SLIDE_RIGHT, IN_DROP, IN_ZOOM, IN_SPIN, IN_TYPEWRITER)
    val outIds: List<String> = listOf(OUT_FADE, OUT_SHRINK, OUT_SLIDE_UP, OUT_SLIDE_DOWN, OUT_SLIDE_LEFT, OUT_SLIDE_RIGHT, OUT_FALL, OUT_ZOOM, OUT_SPIN, OUT_ERASE)
    val loopIds: List<String> = listOf(LOOP_PULSE, LOOP_WOBBLE, LOOP_SHAKE, LOOP_BOUNCE, LOOP_FLOAT, LOOP_SPIN, LOOP_BLINK)

    /** The ids of [kind]'s tab, in tile order (None is the tab's first tile and isn't an id). */
    fun idsOf(kind: TextAnimKind): List<String> = when (kind) {
        TextAnimKind.IN -> inIds
        TextAnimKind.OUT -> outIds
        TextAnimKind.LOOP -> loopIds
    }

    /** Whether this build draws [id] as an animation of [kind]. */
    fun isKnown(kind: TextAnimKind, id: String): Boolean = id in idsOf(kind)

    /** The default length of an In or Out, and its slider's range and step (µs). */
    const val DEFAULT_DURATION_US = 500_000L
    const val MIN_DURATION_US = 100_000L
    const val MAX_DURATION_US = 2_000_000L
    const val DURATION_STEP_US = 100_000L

    /** Typewriter and Erase show one character per this long by default, within [DEFAULT_DURATION_US] to [MAX_DURATION_US]. */
    const val PER_CHARACTER_US = 40_000L

    /** One loop cycle at Slow, Normal and Fast (µs). Shake ignores them ([SHAKE_SLOTS_PER_SECOND]). */
    const val CYCLE_SLOW_US = 2_000_000L
    const val CYCLE_NORMAL_US = 1_000_000L
    const val CYCLE_FAST_US = 500_000L
    val cycles: List<Long> = listOf(CYCLE_SLOW_US, CYCLE_NORMAL_US, CYCLE_FAST_US)

    /** The most Blink cycles in a second (WCAG 2.3.1 allows 3 flashes): Fast is 0.5 s, so 2 (spec → Flashing). */
    const val MAX_BLINK_CYCLES_PER_SECOND = 2

    // Shares of the canvas's shorter side, so every output size agrees (spec → How an animation draws).
    const val SLIDE_SHARE = 0.25f
    const val DROP_SHARE = 0.35f
    const val FALL_SHARE = 0.5f
    const val SHAKE_SHARE = 0.012f
    const val BOUNCE_SHARE = 0.04f
    const val FLOAT_SHARE = 0.02f

    const val POP_OVERSHOOT = 1.15f
    /** Where Pop's first, growing part ends, as a share of its progress. */
    const val POP_GROW_SHARE = 0.6f
    const val POP_FADE_SHARE = 0.2f
    const val DROP_FADE_SHARE = 0.15f
    /** Fall starts fading at this share of its progress. */
    const val FALL_FADE_FROM = 0.6f
    /** Zoom starts (or ends) this many times bigger, and Spin half a turn away (L-43). */
    const val ZOOM_SCALE = 1.6f
    const val ZOOM_FADE_SHARE = 0.3f
    const val SPIN_DEGREES = 180f
    const val PULSE_AMPLITUDE = 0.04f
    const val WOBBLE_DEGREES = 4f
    const val BLINK_DEPTH = 0.7f
    const val SHAKE_SLOTS_PER_SECOND = 30

    /** The easing Béziers (x1, y1, x2, y2): Out, In and Smooth, the same curves as the keyframes. */
    val easeOut: List<Float> = listOf(0f, 0f, 0.58f, 1f)
    val easeIn: List<Float> = listOf(0.42f, 0f, 1f, 1f)
    val smooth: List<Float> = listOf(0.42f, 0f, 0.58f, 1f)

    /** The default animation [id] of [kind] for a caption whose words are [text]: 0.5 s, 1 s for a loop, or 0.04 s a character for Typewriter and Erase. */
    fun defaultOf(kind: TextAnimKind, id: String, text: String): TextAnim = resolved(TextAnim(id, if (kind == TextAnimKind.LOOP) CYCLE_NORMAL_US else DEFAULT_DURATION_US), text, byText = true)

    /** [anim] with the by-text length of Typewriter and Erase filled in when [byText] (or when its length is 0); anything else unchanged. */
    fun resolved(anim: TextAnim, text: String, byText: Boolean = false): TextAnim {
        if (anim.id != IN_TYPEWRITER && anim.id != OUT_ERASE) return anim
        if (!byText && anim.durationUs > 0) return anim
        val length = (text.graphemeCount() * PER_CHARACTER_US).coerceIn(DEFAULT_DURATION_US, MAX_DURATION_US)
        return anim.copy(durationUs = length)
    }

    /** True for the animations that reveal letters ([TextAnimationCatalog.IN_TYPEWRITER], [OUT_ERASE]). */
    fun revealsLetters(id: String): Boolean = id == IN_TYPEWRITER || id == OUT_ERASE
}

/**
 * The three animation slots together: what "last style used" remembers beside the [CaptionStyle], what a [TextLook] sets, and, saved, how a clip, an overlay or
 * a sticker moves (L-43, schema 29). [loopOffsetUs] is where in its cycle the loop is at the item's first frame ([TextItem.loopOffsetUs]).
 */
@Serializable
data class TextAnimationSet(val animIn: TextAnim? = null, val animOut: TextAnim? = null, val animLoop: TextAnim? = null, val loopOffsetUs: Long = 0L) {
    val isEmpty: Boolean get() = animIn == null && animOut == null && animLoop == null

    companion object {
        val None = TextAnimationSet()
    }
}

/** This caption's three animations. */
val TextItem.animations: TextAnimationSet get() = TextAnimationSet(animIn, animOut, animLoop)
