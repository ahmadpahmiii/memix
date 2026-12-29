package app.memix.core.model.project

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The one part of a clip's sound that plays (L-61, schema 41). The file is never changed; where the voice is in it is worked out on the phone and kept outside the project. */
@Serializable
enum class KeptSound {
    /** The voices, spoken or sung. */
    @SerialName("voice") VOICE,

    /** Everything but the voices: the song, and any other sound. */
    @SerialName("music") MUSIC,
}
