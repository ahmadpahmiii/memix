package app.memix.core.model.project

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.roundToLong

/** The shapes of a second-order (biquad) filter (the audio EQ cookbook's): the voice presets and the Bass tab are built from them. */
enum class BiquadShape { LOW_SHELF, HIGH_SHELF, HIGH_PASS, LOW_PASS }

/** One filter: [gainDb] only matters to a shelf; [quality] is the filter's Q (0.707 is the flat, Butterworth one). */
data class BiquadSpec(val shape: BiquadShape, val frequencyHz: Float, val gainDb: Float = 0f, val quality: Float = FLAT_QUALITY) {
    companion object {
        const val FLAT_QUALITY = 0.707f
    }
}

/**
 * A feedback delay: the sound plus [wet] times what it was [delayUs] ago, and [feedback] of that comes back again. [dampingHz] above 0
 * rolls the highs off each repeat (a dull room); 0 leaves them.
 */
data class EchoSpec(val delayUs: Long, val feedback: Float, val wet: Float, val dampingHz: Float = 0f) {
    /** How long the repeats take to fall under [AUDIBLE_FLOOR] of the sound, µs; the engine rings the clip out this far. */
    val tailUs: Long
        get() {
            if (wet <= AUDIBLE_FLOOR) return delayUs
            val repeats = if (feedback <= 0f) 1.0 else ceil(ln(AUDIBLE_FLOOR / wet.toDouble()) / ln(feedback.toDouble()))
            return ((repeats + 1) * delayUs).roundToLong()
        }

    private companion object {
        /** About -50 dB. */
        const val AUDIBLE_FLOOR = 0.003
    }
}

/** A ring modulator: the sound times a sine of [frequencyHz], [mix] of it (0 to 1) against the plain sound. */
data class RingModulation(val frequencyHz: Float, val mix: Float)

/**
 * A voice that wavers (L-48): the sound is heard [delayUs] to [delayUs] + [depthUs] late, [rateHz] times a second back and forth, which bends its
 * pitch; [mix] of it (0 to 1) against the plain sound. At 1 it is one shaky voice, at a half it is two voices at once.
 */
data class WobbleSpec(val rateHz: Float, val depthUs: Long, val mix: Float = 1f, val delayUs: Long = 0)

/**
 * A voice preset as the parts of the chain it plays first (P3-09b): a pitch shift, filters, a ring modulator, a soft clip
 * ([drive] 0 to 1, the Distortion slider's curve), the wobbles (L-48) and an echo, in that order. Declarative like every effect, so each engine builds the same voice.
 */
data class VoiceRecipe(
    val pitchSemitones: Int = 0,
    val filters: List<BiquadSpec> = emptyList(),
    val ringModulation: RingModulation? = null,
    val drive: Float = 0f,
    val wobbles: List<WobbleSpec> = emptyList(),
    val echo: EchoSpec? = null,
)

/**
 * The presets: P3-09b's five and L-48's twelve. They start a character and never touch a slider (spec P3-09 → Voice); the numbers are tuned by ear and the owner
 * listens at QA, so changing one changes how old drafts sound (not their shape: no schema change).
 */
object VoiceRecipes {
    private val CHIPMUNK = VoiceRecipe(pitchSemitones = 7, filters = listOf(BiquadSpec(BiquadShape.HIGH_SHELF, 3_000f, gainDb = 5f)))
    private val HELIUM = VoiceRecipe(pitchSemitones = 11, filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 250f)))
    private val GIANT = VoiceRecipe(
        pitchSemitones = -6,
        filters = listOf(BiquadSpec(BiquadShape.LOW_SHELF, 200f, gainDb = 6f), BiquadSpec(BiquadShape.LOW_PASS, 6_000f)),
    )
    private val MONSTER = VoiceRecipe(
        pitchSemitones = -9,
        filters = listOf(BiquadSpec(BiquadShape.LOW_SHELF, 160f, gainDb = 5f)),
        drive = 0.05f,
        wobbles = listOf(WobbleSpec(rateHz = 0.7f, depthUs = 9_000, mix = 0.5f, delayUs = 12_000)),
    )
    private val TRAILER = VoiceRecipe(
        pitchSemitones = -4,
        filters = listOf(BiquadSpec(BiquadShape.LOW_SHELF, 180f, gainDb = 7f), BiquadSpec(BiquadShape.HIGH_SHELF, 4_000f, gainDb = 3f)),
        echo = EchoSpec(delayUs = 95_000, feedback = 0.35f, wet = 0.22f, dampingHz = 3_000f),
    )
    private val ROBOT = VoiceRecipe(
        ringModulation = RingModulation(frequencyHz = 50f, mix = 0.85f),
        echo = EchoSpec(delayUs = 6_000, feedback = 0.55f, wet = 0.9f),
    )
    private val ALIEN = VoiceRecipe(
        pitchSemitones = 4,
        ringModulation = RingModulation(frequencyHz = 140f, mix = 0.45f),
        drive = 0.03f,
        wobbles = listOf(WobbleSpec(rateHz = 9f, depthUs = 2_500)),
        echo = EchoSpec(delayUs = 60_000, feedback = 0.3f, wet = 0.3f),
    )
    private val GHOST = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 350f)),
        wobbles = listOf(WobbleSpec(rateHz = 3f, depthUs = 6_000)),
        echo = EchoSpec(delayUs = 230_000, feedback = 0.55f, wet = 0.6f, dampingHz = 3_500f),
    )

    /** The tremble is in the pitch (the wobble) and in the loudness (a very slow ring modulation, which only turns it down and up). */
    private val SCARED = VoiceRecipe(ringModulation = RingModulation(frequencyHz = 7f, mix = 0.3f), wobbles = listOf(WobbleSpec(rateHz = 7f, depthUs = 2_600)))
    private val MEGAPHONE = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 500f, quality = 0.9f), BiquadSpec(BiquadShape.LOW_PASS, 3_500f)),
        drive = 0.15f,
    )
    private val PHONE = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 450f), BiquadSpec(BiquadShape.HIGH_PASS, 450f), BiquadSpec(BiquadShape.LOW_PASS, 3_000f), BiquadSpec(BiquadShape.LOW_PASS, 3_000f)),
    )
    private val WALKIE_TALKIE = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 800f, quality = 1.2f), BiquadSpec(BiquadShape.LOW_PASS, 2_300f, quality = 1.2f)),
        drive = 0.15f,
    )
    private val OLD_RADIO = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 300f), BiquadSpec(BiquadShape.LOW_PASS, 2_600f)),
        drive = 0.03f,
        wobbles = listOf(WobbleSpec(rateHz = 0.9f, depthUs = 7_000)),
    )
    private val UNDERWATER = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.LOW_PASS, 500f), BiquadSpec(BiquadShape.LOW_PASS, 700f)),
        drive = 0.04f,
        wobbles = listOf(WobbleSpec(rateHz = 2.3f, depthUs = 9_000)),
    )
    private val CAVE = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.LOW_PASS, 2_800f)),
        echo = EchoSpec(delayUs = 180_000, feedback = 0.5f, wet = 0.55f, dampingHz = 2_200f),
    )

    private val STADIUM = VoiceRecipe(
        filters = listOf(BiquadSpec(BiquadShape.HIGH_PASS, 200f), BiquadSpec(BiquadShape.LOW_PASS, 5_000f)),
        echo = EchoSpec(delayUs = 340_000, feedback = 0.45f, wet = 0.45f, dampingHz = 3_000f),
    )

    /** Two wobbles after each other, each half plain: four voices, none quite in tune or in time. */
    private val CHOIR = VoiceRecipe(
        drive = 0.04f,
        wobbles = listOf(WobbleSpec(rateHz = 0.8f, depthUs = 11_000, mix = 0.5f, delayUs = 18_000), WobbleSpec(rateHz = 1.3f, depthUs = 7_000, mix = 0.5f, delayUs = 31_000)),
        echo = EchoSpec(delayUs = 120_000, feedback = 0.35f, wet = 0.25f, dampingHz = 3_500f),
    )

    /** The recipe of [preset]; null for None. */
    fun of(preset: VoicePreset): VoiceRecipe? = when (preset) {
        VoicePreset.NONE -> null
        VoicePreset.CHIPMUNK -> CHIPMUNK
        VoicePreset.HELIUM -> HELIUM
        VoicePreset.GIANT -> GIANT
        VoicePreset.MONSTER -> MONSTER
        VoicePreset.TRAILER -> TRAILER
        VoicePreset.ROBOT -> ROBOT
        VoicePreset.ALIEN -> ALIEN
        VoicePreset.GHOST -> GHOST
        VoicePreset.SCARED -> SCARED
        VoicePreset.MEGAPHONE -> MEGAPHONE
        VoicePreset.PHONE -> PHONE
        VoicePreset.WALKIE_TALKIE -> WALKIE_TALKIE
        VoicePreset.OLD_RADIO -> OLD_RADIO
        VoicePreset.UNDERWATER -> UNDERWATER
        VoicePreset.CAVE -> CAVE
        VoicePreset.STADIUM -> STADIUM
        VoicePreset.CHOIR -> CHOIR
    }
}
