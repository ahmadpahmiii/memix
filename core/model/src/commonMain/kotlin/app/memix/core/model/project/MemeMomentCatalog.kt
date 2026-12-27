package app.memix.core.model.project

/**
 * A meme moment (L-31, spec docs/ux/specs/L-31-meme-moments.md): a whole joke in one tap, made of things the app already has. [effects] and the sticker start together
 * with the hit of the sound; the sticker stays for [lengthUs]. With [freezes] the picture holds first, and everything lands on the held frame.
 */
data class MemeMoment(
    val id: String,
    val lengthUs: Long,
    val effects: List<MomentEffect>,
    /** The catalog id of one of the starter sounds, which come with the app, so a moment works offline. */
    val soundId: String,
    val sticker: MomentSticker,
    val freezes: Boolean = false,
)

/** One effect of a [MemeMoment], from its start for [lengthUs]; its strength is the effect's own default. */
data class MomentEffect(val effectId: String, val lengthUs: Long)

/** The sticker of a [MemeMoment]: one of the packs that come with the app, and where it lands. */
data class MomentSticker(val packId: String, val stickerId: String, val transform: Transform)

/** The meme moments, in the order of their sheet. Ids go to analytics and are never renamed; nothing of a moment but its items is saved in a draft. */
object MemeMomentCatalog {
    val all: List<MemeMoment> = listOf(
        MemeMoment("boom", 1_200_000, listOf(MomentEffect("zoom_punch", 600_000), MomentEffect("shake", 600_000)), DEEP_BOOM, middle("memix-marks", "boom", 2f)),
        MemeMoment("wait_what", 2_000_000, listOf(MomentEffect("slow_push", 2_000_000)), RECORD_SCRATCH, above("memix-confused", "questions"), freezes = true),
        MemeMoment("so_sad", 4_000_000, listOf(MomentEffect("mono", 4_000_000), MomentEffect("slow_push", 4_000_000)), SAD_TROMBONE, corner("cat-cry")),
        MemeMoment("too_cool", 2_000_000, listOf(MomentEffect("zoom_punch", 600_000)), WHOOSH, middle("memix-faces", "sunglasses", 1.4f), freezes = true),
        MemeMoment("awkward", 3_000_000, listOf(MomentEffect("slow_push", 3_000_000)), CRICKETS, corner("cat-stare")),
        MemeMoment("wrong", 1_200_000, listOf(MomentEffect("shake", 500_000)), BUZZER, middle("memix-hands", "hand-bad", 1.8f)),
        MemeMoment("fail", 2_000_000, listOf(MomentEffect("mono", 2_000_000)), CARTOON_FALL, middle("memix-faces", "skull", 1.8f), freezes = true),
        MemeMoment("funny", 3_000_000, listOf(MomentEffect("bounce", 2_000_000)), SITCOM_LAUGH, corner("cat-laugh")),
    )

    fun of(id: String): MemeMoment? = all.firstOrNull { it.id == id }

    // Over a face in the middle of the picture, above a head, and next to the person: the places a joke's sticker is put. The user drags it from there.
    private fun middle(packId: String, stickerId: String, scale: Float) = MomentSticker(packId, stickerId, Transform(centerX = 0.5f, centerY = 0.4f, scale = scale))
    private fun above(packId: String, stickerId: String) = MomentSticker(packId, stickerId, Transform(centerX = 0.5f, centerY = 0.2f, scale = 1.2f))
    private fun corner(stickerId: String) = MomentSticker("memix-characters", stickerId, Transform(centerX = 0.74f, centerY = 0.76f, scale = 1.3f))
}

// The starter pack's ids (files/starter-sounds/manifest.json).
private const val DEEP_BOOM = "5f573504-7617-55fd-ae51-e878602ff727"
private const val RECORD_SCRATCH = "c639dab2-ac87-5e0d-8dc7-29ffe2ab038d"
private const val SAD_TROMBONE = "f23a5025-7b39-5b34-9a0c-40eac1a1a9e8"
private const val WHOOSH = "0fa01b92-fb35-5afa-b1fd-c7c35f8e10cc"
private const val CRICKETS = "7afc46a0-5fd7-5eea-8360-4ee9f2be629d"
private const val BUZZER = "b03bbcfb-075a-56aa-b83b-4075feefd73e"
private const val CARTOON_FALL = "af141ed9-45db-5cd9-ac73-b0fbe738917d"
private const val SITCOM_LAUGH = "0f8b7c33-2030-5d1a-b120-5c0ca722a720"
