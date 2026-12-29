package app.memix.core.model.project

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * How an overlay mixes with the picture beneath it (P4-03a), in the panel's order. The serial names are saved in drafts and sent as the `value` of `tool_use` `blend`: never rename.
 *
 * The numbers are the whole recipe. Per colour channel, 0 to 1, with u the picture beneath and v the overlay faded by its opacity towards [rest], the value that changes nothing:
 * `beneath * u + above * v + product * u * v + apart * |u - v|`, held to 0..1. The iPhone's kernel (`blend.cikernel`) computes exactly this; Android's GPU has each one as a fixed blend.
 */
@Serializable
enum class ClipBlend(val id: String, val rest: Float, val beneath: Float, val above: Float, val product: Float, val apart: Float) {
    /** The overlay covers what is beneath; its numbers are never used. */
    @SerialName("normal") NORMAL("normal", rest = 0f, beneath = 0f, above = 1f, product = 0f, apart = 0f),

    /** Black goes away. */
    @SerialName("screen") SCREEN("screen", rest = 0f, beneath = 1f, above = 1f, product = -1f, apart = 0f),

    /** White goes away. */
    @SerialName("multiply") MULTIPLY("multiply", rest = 1f, beneath = 0f, above = 0f, product = 1f, apart = 0f),

    /** The light of both. */
    @SerialName("add") ADD("add", rest = 0f, beneath = 1f, above = 1f, product = 0f, apart = 0f),

    /** The lighter of the two. */
    @SerialName("lighten") LIGHTEN("lighten", rest = 0f, beneath = 0.5f, above = 0.5f, product = 0f, apart = 0.5f),

    /** The darker of the two. */
    @SerialName("darken") DARKEN("darken", rest = 1f, beneath = 0.5f, above = 0.5f, product = 0f, apart = -0.5f),

    /** Middle gray goes away: darker parts darken, lighter parts lighten. */
    @SerialName("texture") TEXTURE("texture", rest = 0.5f, beneath = 0f, above = 0f, product = 2f, apart = 0f),

    /** Black goes away, white turns what is beneath into its negative. */
    @SerialName("exclusion") EXCLUSION("exclusion", rest = 0f, beneath = 1f, above = 1f, product = -2f, apart = 0f),
}
