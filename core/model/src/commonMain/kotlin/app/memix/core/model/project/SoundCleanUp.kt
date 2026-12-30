package app.memix.core.model.project

import kotlin.math.exp
import kotlin.math.ln
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * How the sound of a clip is cleaned up (L-53, schema 35): less of the steady noise behind the voice, and quiet and loud words brought closer together. The source file is never
 * changed. It works by what was heard in the whole file ([profile]), so the first word after a jump sounds the same as any other, and the preview the same as the export.
 */
@Serializable
@SerialName("sound_clean_up")
data class SoundCleanUp(
    /** How much of the noise goes, 0 (none) to 1. */
    val lessNoise: Float = 0f,
    /** How close together quiet and loud parts come, 0 (as recorded) to 1. */
    val evenLoudness: Float = 0f,
    val profile: SoundProfile,
) {
    val isOff: Boolean get() = lessNoise <= 0f && evenLoudness <= 0f
}

/** What was heard in a sound file: the noise that is there all the time, and how loud the rest is. */
@Serializable
@SerialName("sound_profile")
data class SoundProfile(
    /** The steady noise at [BANDS] pitches ([bandOf]), in decibels per hertz below full scale. */
    val noiseDb: List<Int>,
    /** How loud the file is while something is heard, in decibels below full scale, weighed as an ear does. */
    val loudnessDb: Int,
) {
    companion object {
        /** 50 Hz apart at the bottom, where a fan hums, and farther apart higher up; the last one is at about 20 kHz. */
        const val BANDS = 48
        const val QUIETEST_DB = -150

        /** Where [hz] is between the bands: 2.5 is halfway from the third to the fourth. */
        fun bandOf(hz: Float): Float = STRETCH * ln(1f + hz / BEND_HZ)

        fun hzOf(band: Float): Float = BEND_HZ * (exp(band / STRETCH) - 1f)

        private const val BEND_HZ = 700f
        private const val STRETCH = 14f
    }
}
