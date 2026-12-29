package app.memix.core.model.project

import kotlinx.serialization.Serializable

/**
 * What a mouth sticker says (L-38, schema 28): [opening] has one digit for every [STEP_US] of the sound [soundItemId], from 0 (shut) to [WIDEST] (wide open). Measured once, when
 * the sound was chosen, so the preview, the export and an iPhone draw the same mouth without reading the sound. Before and after it the mouth is shut.
 */
@Serializable
data class MouthTrack(val soundItemId: String, val opening: String) {
    /** The picture of the mouth at timeline time [timeUs], for a sticker that starts at [startUs] and is [trimInUs] into the sound there. */
    fun frameAt(timeUs: Long, startUs: Long, trimInUs: Long): Int {
        val intoSoundUs = timeUs - startUs + trimInUs
        if (intoSoundUs < 0) return 0
        return opening.getOrNull((intoSoundUs / STEP_US).toInt())?.digitToIntOrNull()?.coerceAtMost(WIDEST) ?: 0
    }

    companion object {
        /** 15 a second: every second picture of a 30 fps video, the pace cartoons move a mouth at. */
        const val STEP_US = 66_667L

        /** The pictures 0 to this one of every mouth file go from shut to wide open (`content/moving-stickers/stickers.mjs`). */
        const val WIDEST = 4
    }
}

/** The mouths that come with the app: a tab of the Stickers sheet, and the choices of Make it talk (L-38). */
object MouthCatalog {
    const val PACK_ID = "memix-mouths"
    val ids: List<String> = listOf("mouth-smile", "mouth-lips", "mouth-teeth", "mouth-fangs", "mouth-muzzle", "mouth-beak")

    /** The one that lands first. */
    val defaultId: String = ids.first()

    /** Which mouth [media] is, or null when it is any other sticker. */
    fun idOf(media: MediaRef): String? = (media.origin as? MediaOrigin.CatalogItem)?.itemId?.substringAfterLast('/')?.takeIf { it in ids }

    /** Where the closed lips are in a mouth's picture, as a share of its height: the jaw drops below them. */
    const val LIPS_AT = 0.33f

    /** A mouth's width as a share of a head's, and how far below the head's middle it is. */
    const val WIDTH_OF_HEAD = 0.42f
    const val BELOW_HEAD_MIDDLE = 0.25f
}
